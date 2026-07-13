// 游戏2全局变量
let networkLayers = [4, 4, 3, 2, 3, 4, 2, 3, 4, 2]; // 默认网络层配置：输入层4，隐藏层8层，输出层2
let networkWeights = []; // 存储权重
let svgContainer = null;
let zoom = null;

// 页面加载完成后初始化
window.onload = function() {
    // 初始化游戏2的神经网络
    initGame2();
};

// 初始化游戏2
function initGame2() {
    // 初始化SVG容器
    initSVGContainer();
    
    // 初始化隐藏层配置
    updateHiddenLayersConfig();
    
    // 初始化权重
    initWeights();
    
    // 绘制神经网络
    drawNetwork();
    
    // 添加事件监听器
    addGame2EventListeners();
}

// 更新隐藏层配置
function updateHiddenLayersConfig() {
    const hiddenLayersConfig = document.getElementById('hidden-layers-config');
    hiddenLayersConfig.innerHTML = '';
    
    // 除了输入层和输出层，其余都是隐藏层
    for (let i = 1; i < networkLayers.length - 1; i++) {
        const inputGroup = document.createElement('div');
        inputGroup.className = 'input-group';
        inputGroup.innerHTML = `
            <label>隐藏层${i}神经元数：</label>
            <input type="number" id="hidden-neurons-${i}" min="1" value="${networkLayers[i]}">
        `;
        hiddenLayersConfig.appendChild(inputGroup);
    }
}

// 初始化SVG容器
function initSVGContainer() {
    const container = d3.select('#network-svg-container');
    const svg = d3.select('#network-svg');
    
    // 清空SVG内容
    svg.selectAll('*').remove();
    
    // 创建主组
    svgContainer = svg.append('g');
}

// 初始化权重
function initWeights() {
    networkWeights = [];
    
    for (let i = 0; i < networkLayers.length - 1; i++) {
        const layerWeights = [];
        for (let j = 0; j < networkLayers[i]; j++) {
            const neuronWeights = [];
            for (let k = 0; k < networkLayers[i + 1]; k++) {
                neuronWeights.push(Math.random() * 2 - 1); // 随机权重 [-1, 1]
            }
            layerWeights.push(neuronWeights);
        }
        networkWeights.push(layerWeights);
    }
}

// 绘制神经网络
function drawNetwork() {
    // 清空SVG容器
    svgContainer.selectAll('*').remove();
    
    // 获取配置选项
    const config = getGame2Config();
    
    // 强制计算容器尺寸
    const container = document.getElementById('network-svg-container');
    const containerWidth = container.clientWidth;
    const containerHeight = container.clientHeight;
    
    // 更新配置中的宽度和高度
    config.width = containerWidth;
    config.height = containerHeight;
    
    // 计算布局
    const layout = calculateLayout(config);
    
    // 直接将svgContainer居中
    svgContainer.attr('transform', `translate(${containerWidth / 2}, ${containerHeight / 2})`);
    
    // 绘制连接边
    drawEdges(layout, config, svgContainer);
    
    // 绘制神经元
    drawNeurons(layout, config, svgContainer);
    
    // 绘制层标签
    if (config.showLayerLabels) {
        drawLayerLabels(layout, config, svgContainer);
    }
    
    // 显示总参数数量
    drawTotalParams(layout, config, svgContainer);
}

// 获取游戏2配置
function getGame2Config() {
    const container = document.getElementById('network-svg-container');
    return {
        // 连接边样式
        edgeWidthProportional: document.getElementById('edge-width-proportional').checked,
        edgeOpacityProportional: document.getElementById('edge-opacity-proportional').checked,
        edgeColorProportional: document.getElementById('edge-color-proportional').checked,
        positiveEdgeColor: document.getElementById('positive-edge-color').value,
        negativeEdgeColor: document.getElementById('negative-edge-color').value,
        defaultEdgeColor: document.getElementById('default-edge-color').value,
        edgeWidth: parseInt(document.getElementById('edge-width').value),
        edgeOpacity: parseFloat(document.getElementById('edge-opacity').value),
        useBezierCurves: document.getElementById('use-bezier-curves').checked,
        
        // 节点样式
        nodeDiameter: parseInt(document.getElementById('node-diameter').value),
        nodeColor: document.getElementById('node-color').value,
        nodeBorderColor: document.getElementById('node-border-color').value,
        
        // 布局样式
        layerSpacing: parseInt(document.getElementById('layer-spacing').value),
        direction: document.getElementById('direction').value,
        showBiasUnits: document.getElementById('show-bias-units').checked,
        showLayerLabels: document.getElementById('show-layer-labels').checked,
        showArrowheads: document.getElementById('show-arrowheads').value,
        
        // 其他
        width: container.clientWidth,
        height: container.clientHeight
    };
}

// 计算布局
function calculateLayout(config) {
    const layers = [];
    const { direction, layerSpacing, nodeDiameter, width, height } = config;
    
    if (direction === 'horizontal') {
        // 直接计算每个层的位置，确保它们都在容器内
        const layerCount = networkLayers.length;
        const containerWidth = width;
        const containerHeight = height;
        
        // 计算每层的x位置，确保均匀分布且在容器内
        const firstLayerX = -containerWidth * 0.35;
        const lastLayerX = containerWidth * 0.35;
        const adjustedLayerSpacing = (lastLayerX - firstLayerX) / (layerCount - 1);
        
        // 计算垂直方向的布局
        let maxNeuronCount = Math.max(...networkLayers);
        const totalHeight = (maxNeuronCount - 1) * (nodeDiameter + 10);
        const startY = -totalHeight / 2;
        
        for (let i = 0; i < layerCount; i++) {
            const layerX = firstLayerX + i * adjustedLayerSpacing;
            const neuronCount = networkLayers[i];
            const layerTotalHeight = (neuronCount - 1) * (nodeDiameter + 10);
            const layerStartY = startY + (totalHeight - layerTotalHeight) / 2;
            
            const neurons = [];
            for (let j = 0; j < neuronCount; j++) {
                neurons.push({ x: layerX, y: layerStartY + j * (nodeDiameter + 10), index: j });
            }
            
            layers.push({
                neurons: neurons,
                x: layerX,
                y: 0,
                index: i
            });
        }
    } else {
        // 动态调整层间距，确保神经网络能够充分利用容器高度
        let adjustedLayerSpacing = layerSpacing;
        const maxPossibleHeight = height * 0.95; // 只预留5%的边距
        const totalHeightNeeded = (networkLayers.length - 1) * adjustedLayerSpacing;
        
        if (totalHeightNeeded > maxPossibleHeight) {
            adjustedLayerSpacing = maxPossibleHeight / (networkLayers.length - 1);
        } else if (totalHeightNeeded < maxPossibleHeight * 0.8) {
            // 如果高度还有富余，适当增加层间距以充分利用空间
            adjustedLayerSpacing = maxPossibleHeight / (networkLayers.length - 1);
        }
        
        const totalHeight = (networkLayers.length - 1) * adjustedLayerSpacing;
        const startY = -totalHeight / 2;
        
        for (let i = 0; i < networkLayers.length; i++) {
            const layerY = startY + i * adjustedLayerSpacing;
            const neuronCount = networkLayers[i];
            const totalWidth = (neuronCount - 1) * (nodeDiameter + 10);
            const startX = -totalWidth / 2;
            
            const neurons = [];
            for (let j = 0; j < neuronCount; j++) {
                neurons.push({ x: startX + j * (nodeDiameter + 10), y: layerY, index: j });
            }
            
            layers.push({
                neurons: neurons,
                x: 0,
                y: layerY,
                index: i
            });
        }
    }
    
    return layers;
}



// 绘制连接边
function drawEdges(layout, config, container) {
    const { edgeWidthProportional, edgeOpacityProportional, edgeColorProportional, 
            positiveEdgeColor, negativeEdgeColor, defaultEdgeColor, 
            edgeWidth, edgeOpacity, useBezierCurves, showArrowheads, direction } = config;
    
    const edges = [];
    
    for (let i = 0; i < layout.length - 1; i++) {
        const sourceLayer = layout[i];
        const targetLayer = layout[i + 1];
        
        for (let j = 0; j < sourceLayer.neurons.length; j++) {
            for (let k = 0; k < targetLayer.neurons.length; k++) {
                const weight = networkWeights[i][j][k];
                edges.push({
                    source: sourceLayer.neurons[j],
                    target: targetLayer.neurons[k],
                    weight: weight,
                    sourceLayer: i,
                    targetLayer: i + 1
                });
            }
        }
    }
    
    // 绘制边
    const edgePaths = container.selectAll('.edge')
        .data(edges)
        .enter()
        .append('path')
        .attr('class', 'edge')
        .attr('fill', 'none')
        .attr('marker-end', function(d) {
            if (showArrowheads === 'none') return null;
            return `url(#${showArrowheads}-arrowhead)`;
        });
    
    // 更新边的属性
    edgePaths.attr('d', function(d) {
        if (useBezierCurves) {
            if (direction === 'horizontal') {
                const controlPointOffset = 50;
                return `M ${d.source.x} ${d.source.y} C ${d.source.x + controlPointOffset} ${d.source.y}, ${d.target.x - controlPointOffset} ${d.target.y}, ${d.target.x} ${d.target.y}`;
            } else {
                const controlPointOffset = 50;
                return `M ${d.source.x} ${d.source.y} C ${d.source.x} ${d.source.y + controlPointOffset}, ${d.target.x} ${d.target.y - controlPointOffset}, ${d.target.x} ${d.target.y}`;
            }
        } else {
            return `M ${d.source.x} ${d.source.y} L ${d.target.x} ${d.target.y}`;
        }
    })
    .attr('stroke', function(d) {
        if (edgeColorProportional) {
            const t = (d.weight + 1) / 2; // 归一化到 [0, 1]
            return d3.interpolate(negativeEdgeColor, positiveEdgeColor)(t);
        } else {
            return defaultEdgeColor;
        }
    })
    .attr('stroke-width', function(d) {
        if (edgeWidthProportional) {
            return edgeWidth * Math.abs(d.weight);
        } else {
            return edgeWidth;
        }
    })
    .attr('stroke-opacity', function(d) {
        if (edgeOpacityProportional) {
            return edgeOpacity * Math.abs(d.weight);
        } else {
            return edgeOpacity;
        }
    });
    
    // 创建箭头标记
    createArrowheads(showArrowheads, positiveEdgeColor);
}

// 绘制神经元
function drawNeurons(layout, config, container) {
    const { nodeDiameter, nodeColor, nodeBorderColor, showBiasUnits } = config;
    
    // 绘制神经元
    for (let i = 0; i < layout.length; i++) {
        const layer = layout[i];
        
        container.selectAll(`.neuron-layer-${i}`)
            .data(layer.neurons)
            .enter()
            .append('circle')
            .attr('class', `neuron neuron-layer-${i}`)
            .attr('cx', function(d) { return d.x; })
            .attr('cy', function(d) { return d.y; })
            .attr('r', nodeDiameter / 2)
            .attr('fill', function(d) {
                // 偏置单元使用不同颜色
                if (showBiasUnits && d.index === 0 && i > 0) {
                    return '#FFD700'; // 金色
                }
                // 输入层使用浅鲑鱼色，输出层使用金色，隐藏层使用浅蓝色
                if (i === 0) {
                    return '#FFA07A'; // 输入层：浅鲑鱼色
                } else if (i === layout.length - 1) {
                    return '#FFD700'; // 输出层：金色
                } else {
                    return '#87CEFA'; // 隐藏层：浅蓝色
                }
            })
            .attr('stroke', nodeBorderColor)
            .attr('stroke-width', 1);
    }
}

// 绘制层标签
function drawLayerLabels(layout, config, container) {
    const { direction, nodeDiameter } = config;
    
    // 计算最大神经元数量和最大高度
    let maxNeurons = 0;
    let maxLabelY = 0;
    
    // 第一次遍历，计算最大神经元数量和最大高度
    layout.forEach(function(layer) {
        const neuronCount = layer.neurons.length;
        if (neuronCount > maxNeurons) {
            maxNeurons = neuronCount;
            // 计算最底部神经元的y坐标
            if (direction === 'horizontal') {
                const bottomNeuron = layer.neurons[neuronCount - 1];
                maxLabelY = bottomNeuron.y + nodeDiameter / 2 + 15;
            } else {
                maxLabelY = layer.y + nodeDiameter / 2 + 15;
            }
        }
    });
    
    // 第二次遍历，绘制标签
    layout.forEach(function(layer, index) {
        const neuronCount = layer.neurons.length;
        let layerText, neuronText;
        if (index === 0) {
            layerText = `输入层`;
            neuronText = `神经元数：${neuronCount}`;
        } else if (index === layout.length - 1) {
            layerText = `输出层`;
            neuronText = `神经元数：${neuronCount}`;
        } else {
            layerText = `隐藏层${index}`;
            neuronText = `神经元数：${neuronCount}`;
        }
        
        let x, y;
        if (direction === 'horizontal') {
            x = layer.x;
            y = maxLabelY;
        } else {
            x = layer.x;
            y = layer.y + nodeDiameter / 2 + 15;
        }
        
        container.append('text')
            .attr('class', 'layer-label')
            .attr('x', x)
            .attr('y', y)
            .attr('text-anchor', 'middle')
            .attr('font-size', '12px')
            .attr('font-weight', 'bold')
            .attr('fill', '#666')
            .text(layerText);
        
        container.append('text')
            .attr('class', 'neuron-count-label')
            .attr('x', x)
            .attr('y', y + 15)
            .attr('text-anchor', 'middle')
            .attr('font-size', '10px')
            .attr('fill', '#999')
            .text(neuronText);
    });
}

// 绘制总参数数量
function drawTotalParams(layout, config, container) {
    const { direction, nodeDiameter } = config;
    const totalParams = calculateTotalParams();
    
    // 找到输出层
    const outputLayer = layout[layout.length - 1];
    let x, y;
    
    if (direction === 'horizontal') {
        // 水平布局：在输出层右侧，增加偏移量避免重叠
        x = outputLayer.x + 100;
        y = outputLayer.y;
    } else {
        // 垂直布局：在输出层下方，增加偏移量避免重叠
        x = outputLayer.x;
        y = outputLayer.y + 100;
    }
    
    container.append('text')
        .attr('class', 'total-params')
        .attr('x', x)
        .attr('y', y)
        .attr('text-anchor', 'middle')
        .attr('font-size', '14px')
        .attr('font-weight', 'bold')
        .attr('fill', '#667eea')
        .text(`总参数数量：${totalParams}`);
}

// 计算总参数数量
function calculateTotalParams() {
    let totalParams = 0;
    for (let i = 0; i < networkLayers.length - 1; i++) {
        totalParams += networkLayers[i] * networkLayers[i + 1];
    }
    return totalParams;
}

// 创建箭头标记
function createArrowheads(type, color) {
    const svg = d3.select('#network-svg');
    const defs = svg.append('defs');
    
    // 清空现有箭头标记
    defs.selectAll('marker').remove();
    
    if (type === 'empty') {
        defs.append('marker')
            .attr('id', 'empty-arrowhead')
            .attr('viewBox', '0 -5 10 10')
            .attr('refX', 15)
            .attr('refY', 0)
            .attr('markerWidth', 6)
            .attr('markerHeight', 6)
            .attr('orient', 'auto')
            .append('path')
            .attr('d', 'M0,-5L10,0L0,5')
            .attr('fill', 'none')
            .attr('stroke', color)
            .attr('stroke-width', 2);
    } else if (type === 'solid') {
        defs.append('marker')
            .attr('id', 'solid-arrowhead')
            .attr('viewBox', '0 -5 10 10')
            .attr('refX', 15)
            .attr('refY', 0)
            .attr('markerWidth', 6)
            .attr('markerHeight', 6)
            .attr('orient', 'auto')
            .append('path')
            .attr('d', 'M0,-5L10,0L0,5')
            .attr('fill', color);
    }
}

// 添加事件监听器
function addGame2EventListeners() {
    // 增加层按钮
    document.getElementById("add-layer-btn").addEventListener("click", function() {
        networkLayers.splice(networkLayers.length - 1, 0, 3); // 在输出层前添加一个隐藏层，默认3个神经元
        updateHiddenLayersConfig();
        initWeights();
        drawNetwork();
    });
    
    // 减少层按钮
    document.getElementById('remove-layer-btn').addEventListener('click', function() {
        if (networkLayers.length > 3) { // 至少保持输入层、一个隐藏层和输出层
            networkLayers.splice(networkLayers.length - 2, 1); // 移除最后一个隐藏层
            updateHiddenLayersConfig();
            initWeights();
            drawNetwork();
        }
    });
    
    // 输入层神经元数变化
    document.getElementById('input-neurons').addEventListener('change', function() {
        const value = parseInt(this.value);
        if (!isNaN(value) && value > 0) {
            networkLayers[0] = value;
            initWeights();
            drawNetwork();
        }
    });
    
    // 输出层神经元数变化
    document.getElementById('output-neurons').addEventListener('change', function() {
        const value = parseInt(this.value);
        if (!isNaN(value) && value > 0) {
            networkLayers[networkLayers.length - 1] = value;
            initWeights();
            drawNetwork();
        }
    });
    
    // 隐藏层神经元数变化
    document.getElementById('hidden-layers-config').addEventListener('change', function(e) {
        if (e.target.type === 'number' && e.target.id.startsWith('hidden-neurons-')) {
            const index = parseInt(e.target.id.split('-')[2]);
            const value = parseInt(e.target.value);
            if (!isNaN(value) && value > 0) {
                networkLayers[index] = value;
                initWeights();
                drawNetwork();
            }
        }
    });
    
    // 其他配置选项变化
    const configElements = [
        'default-edge-color', 'edge-width', 'edge-opacity', 'use-bezier-curves',
        'node-diameter', 'node-color', 'node-border-color',
        'layer-spacing', 'direction', 'show-layer-labels', 'show-arrowheads',
        'show-bias-units', 'edge-width-proportional', 'edge-opacity-proportional', 'edge-color-proportional',
        'positive-edge-color', 'negative-edge-color'
    ];
    
    configElements.forEach(id => {
        const element = document.getElementById(id);
        if (element) {
            element.addEventListener('change', drawNetwork);
        }
    });
    
    // 高级模式切换
    document.getElementById('advanced-mode').addEventListener('change', function() {
        const advancedFeatures = document.getElementById('advanced-features');
        if (this.checked) {
            advancedFeatures.style.display = 'block';
        } else {
            advancedFeatures.style.display = 'none';
        }
        drawNetwork();
    });
    
    // 随机化权重按钮
    document.getElementById('random-weights-btn').addEventListener('click', function() {
        initWeights();
        drawNetwork();
    });
    
    // 下载SVG按钮
    document.getElementById('download-svg-btn').addEventListener('click', function() {
        const svg = document.getElementById('network-svg');
        const svgData = new XMLSerializer().serializeToString(svg);
        const blob = new Blob([svgData], {type: 'image/svg+xml;charset=utf-8'});
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'neural-network.svg';
        link.click();
        URL.revokeObjectURL(url);
    });
}
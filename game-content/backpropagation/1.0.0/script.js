// 全局变量
let recognitionAttempt = 0;

// 页面加载完成后初始化
window.onload = function() {
    // 初始化游戏3的神经网络
    drawRecognitionNetwork();
};

// 绘制识别网络
function drawRecognitionNetwork() {
    const canvas = document.getElementById('recognition-canvas');
    const ctx = canvas.getContext('2d');
    const width = canvas.width;
    const height = canvas.height;
    
    // 清空画布
    ctx.clearRect(0, 0, width, height);
    
    // 网络配置
    const inputNeurons = 4;
    const hiddenNeurons1 = 4;
    const hiddenNeurons2 = 3;
    const outputNeurons = 3;
    
    // 计算各层位置
    const layers = [inputNeurons, hiddenNeurons1, hiddenNeurons2, outputNeurons];
    const layerCount = layers.length;
    const layerWidth = width / (layerCount + 1);
    
    // 绘制各层神经元
    for (let layerIndex = 0; layerIndex < layerCount; layerIndex++) {
        const neuronCount = layers[layerIndex];
        const layerX = (layerIndex + 1) * layerWidth;
        
        // 计算神经元垂直间距
        const neuronSpacing = height / (neuronCount + 1);
        
        // 绘制神经元
        for (let neuronIndex = 0; neuronIndex < neuronCount; neuronIndex++) {
            const neuronY = (neuronIndex + 1) * neuronSpacing;
            
            // 绘制神经元圆圈
            ctx.beginPath();
            ctx.arc(layerX, neuronY, 15, 0, 2 * Math.PI);
            
            // 根据层类型设置颜色
            if (layerIndex === 0) {
                ctx.fillStyle = '#FFA07A'; // 输入层：浅鲑鱼色
            } else if (layerIndex === layerCount - 1) {
                ctx.fillStyle = '#FFD700'; // 输出层：金色
            } else {
                ctx.fillStyle = '#87CEFA'; // 隐藏层：浅蓝色
            }
            
            ctx.fill();
            ctx.strokeStyle = '#333';
            ctx.lineWidth = 1;
            ctx.stroke();
        }
    }
    
    // 绘制连接线
    for (let layerIndex = 0; layerIndex < layerCount - 1; layerIndex++) {
        const currentLayerNeurons = layers[layerIndex];
        const nextLayerNeurons = layers[layerIndex + 1];
        
        const currentLayerX = (layerIndex + 1) * layerWidth;
        const nextLayerX = (layerIndex + 2) * layerWidth;
        
        const currentLayerSpacing = height / (currentLayerNeurons + 1);
        const nextLayerSpacing = height / (nextLayerNeurons + 1);
        
        for (let currentNeuron = 0; currentNeuron < currentLayerNeurons; currentNeuron++) {
            const currentY = (currentNeuron + 1) * currentLayerSpacing;
            
            for (let nextNeuron = 0; nextNeuron < nextLayerNeurons; nextNeuron++) {
                const nextY = (nextNeuron + 1) * nextLayerSpacing;
                
                ctx.beginPath();
                ctx.moveTo(currentLayerX + 15, currentY);
                ctx.lineTo(nextLayerX - 15, nextY);
                ctx.strokeStyle = '#666';
                ctx.lineWidth = 1;
                ctx.stroke();
            }
        }
    }
}

// 游戏3：开始识别
function startRecognition() {
    const selectedImage = document.querySelector('input[name="image"]:checked').value;
    const resultDiv = document.getElementById('recognition-result');
    const backwardBtn = document.getElementById('backward-btn');
    
    // 重置识别尝试次数
    if (recognitionAttempt === 2) {
        recognitionAttempt = 0;
    }
    
    // 显示加载状态
    resultDiv.innerHTML = '<p>正在识别...</p>';
    resultDiv.className = '';
    
    // 隐藏反向传播按钮
    backwardBtn.style.display = 'none';
    
    // 前向传播动画
    animateForwardPropagation(selectedImage);
}

// 前向传播动画
function animateForwardPropagation(selectedImage) {
    const canvas = document.getElementById('recognition-canvas');
    const ctx = canvas.getContext('2d');
    const width = canvas.width;
    const height = canvas.height;
    
    // 网络配置
    const inputNeurons = 4;
    const hiddenNeurons1 = 4;
    const hiddenNeurons2 = 3;
    const outputNeurons = 3;
    
    // 计算各层位置
    const layers = [inputNeurons, hiddenNeurons1, hiddenNeurons2, outputNeurons];
    const layerCount = layers.length;
    const layerWidth = width / (layerCount + 1);
    
    // 计算神经元位置
    const layerPositions = [];
    for (let layerIndex = 0; layerIndex < layerCount; layerIndex++) {
        const neuronCount = layers[layerIndex];
        const layerX = (layerIndex + 1) * layerWidth;
        const neuronSpacing = height / (neuronCount + 1);
        const neurons = [];
        
        for (let neuronIndex = 0; neuronIndex < neuronCount; neuronIndex++) {
            neurons.push({ x: layerX, y: (neuronIndex + 1) * neuronSpacing });
        }
        
        layerPositions.push(neurons);
    }
    
    // 动画步骤
    let step = 0;
    const totalSteps = layerCount - 1;
    
    // 根据选择的图片确定目标输出神经元索引
    // 输出层顺序：猫(0), 兔子(1), 大象(2)
    let targetOutputIndex;
    if (selectedImage === 'cat') {
        targetOutputIndex = 0;
    } else if (selectedImage === 'rabbit') {
        targetOutputIndex = 1;
    } else {
        targetOutputIndex = 2;
    }
    
    // 第一次识别错误时，使用错误的目标索引
    if (recognitionAttempt === 0) {
        // 错误的目标索引：猫→兔子(1), 兔子→大象(2), 大象→猫(0)
        if (selectedImage === 'cat') {
            targetOutputIndex = 1;
        } else if (selectedImage === 'rabbit') {
            targetOutputIndex = 2;
        } else {
            targetOutputIndex = 0;
        }
    }
    
    function animateStep() {
        if (step < totalSteps) {
            // 绘制当前层到下一层的连接
            const currentLayer = layerPositions[step];
            const nextLayer = layerPositions[step + 1];
            
            // 重绘网络
            drawRecognitionNetwork();
            
            // 高亮特定连接路径
            if (step === totalSteps - 1) {
                // 最后一步：隐藏层2到输出层，只高亮目标输出神经元
                for (let i = 0; i < currentLayer.length; i++) {
                    // 只高亮到目标输出神经元的连接
                    ctx.beginPath();
                    ctx.moveTo(currentLayer[i].x + 15, currentLayer[i].y);
                    ctx.lineTo(nextLayer[targetOutputIndex].x - 15, nextLayer[targetOutputIndex].y);
                    ctx.strokeStyle = '#FF6347';
                    ctx.lineWidth = 2;
                    ctx.stroke();
                }
                
                // 高亮目标输出神经元
                ctx.beginPath();
                ctx.arc(nextLayer[targetOutputIndex].x, nextLayer[targetOutputIndex].y, 15, 0, 2 * Math.PI);
                ctx.fillStyle = '#FF6347';
                ctx.fill();
                ctx.strokeStyle = '#333';
                ctx.lineWidth = 1;
                ctx.stroke();
            } else {
                // 中间步骤：只高亮部分连接
                for (let i = 0; i < Math.min(currentLayer.length, 3); i++) {
                    for (let j = 0; j < Math.min(nextLayer.length, 3); j++) {
                        ctx.beginPath();
                        ctx.moveTo(currentLayer[i].x + 15, currentLayer[i].y);
                        ctx.lineTo(nextLayer[j].x - 15, nextLayer[j].y);
                        ctx.strokeStyle = '#FF6347';
                        ctx.lineWidth = 2;
                        ctx.stroke();
                    }
                }
            }
            
            step++;
            setTimeout(animateStep, 1000);
        } else {
            // 动画完成，显示结果
            showRecognitionResult(selectedImage);
        }
    }
    
    animateStep();
}

// 显示识别结果
function showRecognitionResult(selectedImage) {
    const resultDiv = document.getElementById('recognition-result');
    const backwardBtn = document.getElementById('backward-btn');
    
    recognitionAttempt++;
    
    if (recognitionAttempt === 1) {
        // 第一次故意输出错误结果
        let wrongResult;
        let wrongImage;
        if (selectedImage === 'cat') {
            wrongResult = '兔子';
            wrongImage = 'rabbit';
        } else if (selectedImage === 'rabbit') {
            wrongResult = '大象';
            wrongImage = 'elephant';
        } else {
            wrongResult = '猫';
            wrongImage = 'cat';
        }
        
        resultDiv.innerHTML = `<p>识别结果：${wrongResult}</p><img src="assets/${wrongImage}.jpg" alt="${wrongResult}" width="100" height="100"><p>识别错误，请点击"反向传播"按钮进行调整。</p>`;
        resultDiv.className = 'incorrect';
        backwardBtn.style.display = 'block';
    } else {
        // 第二次输出正确结果
        let correctResult;
        if (selectedImage === 'cat') {
            correctResult = '猫';
        } else if (selectedImage === 'rabbit') {
            correctResult = '兔子';
        } else {
            correctResult = '大象';
        }
        
        resultDiv.innerHTML = `<p>识别结果：${correctResult}</p><img src="assets/${selectedImage}.jpg" alt="${correctResult}" width="100" height="100"><p>识别正确！神经网络通过反向传播学习到了正确的特征。</p>`;
        resultDiv.className = 'correct';
        backwardBtn.style.display = 'none';
    }
}

// 反向传播
function backwardPropagation() {
    const canvas = document.getElementById('recognition-canvas');
    const ctx = canvas.getContext('2d');
    
    // 动画步骤
    let step = 0;
    const totalSteps = 3;
    
    function animateBackwardStep() {
        if (step < totalSteps) {
            // 绘制反向传播动画
            drawBackwardPropagation(step);
            step++;
            setTimeout(animateBackwardStep, 1000);
        } else {
            // 反向传播完成，重新前向传播
            setTimeout(() => {
                animateForwardPropagation(document.querySelector('input[name="image"]:checked').value);
            }, 500);
        }
    }
    
    animateBackwardStep();
}

// 绘制反向传播
function drawBackwardPropagation(step) {
    const canvas = document.getElementById('recognition-canvas');
    const ctx = canvas.getContext('2d');
    const width = canvas.width;
    const height = canvas.height;
    
    // 重绘网络
    drawRecognitionNetwork();
    
    // 网络配置
    const inputNeurons = 4;
    const hiddenNeurons1 = 4;
    const hiddenNeurons2 = 3;
    const outputNeurons = 3;
    
    // 计算各层位置
    const layers = [inputNeurons, hiddenNeurons1, hiddenNeurons2, outputNeurons];
    const layerCount = layers.length;
    const layerWidth = width / (layerCount + 1);
    
    // 计算神经元位置
    const layerPositions = [];
    for (let layerIndex = 0; layerIndex < layerCount; layerIndex++) {
        const neuronCount = layers[layerIndex];
        const layerX = (layerIndex + 1) * layerWidth;
        const neuronSpacing = height / (neuronCount + 1);
        const neurons = [];
        
        for (let neuronIndex = 0; neuronIndex < neuronCount; neuronIndex++) {
            neurons.push({ x: layerX, y: (neuronIndex + 1) * neuronSpacing });
        }
        
        layerPositions.push(neurons);
    }
    
    // 绘制反向传播路径（只选择部分连接线）
    if (step === 0) {
        // 输出层到隐藏层2
        const outputLayer = layerPositions[3];
        const hiddenLayer2 = layerPositions[2];
        
        // 只高亮部分连接
        ctx.beginPath();
        ctx.moveTo(outputLayer[0].x - 15, outputLayer[0].y);
        ctx.lineTo(hiddenLayer2[0].x + 15, hiddenLayer2[0].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(outputLayer[1].x - 15, outputLayer[1].y);
        ctx.lineTo(hiddenLayer2[1].x + 15, hiddenLayer2[1].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(outputLayer[2].x - 15, outputLayer[2].y);
        ctx.lineTo(hiddenLayer2[2].x + 15, hiddenLayer2[2].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
    } else if (step === 1) {
        // 隐藏层2到隐藏层1
        const hiddenLayer2 = layerPositions[2];
        const hiddenLayer1 = layerPositions[1];
        
        // 只高亮部分连接
        ctx.beginPath();
        ctx.moveTo(hiddenLayer2[0].x - 15, hiddenLayer2[0].y);
        ctx.lineTo(hiddenLayer1[0].x + 15, hiddenLayer1[0].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(hiddenLayer2[1].x - 15, hiddenLayer2[1].y);
        ctx.lineTo(hiddenLayer1[1].x + 15, hiddenLayer1[1].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(hiddenLayer2[2].x - 15, hiddenLayer2[2].y);
        ctx.lineTo(hiddenLayer1[2].x + 15, hiddenLayer1[2].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
    } else if (step === 2) {
        // 隐藏层1到输入层
        const hiddenLayer1 = layerPositions[1];
        const inputLayer = layerPositions[0];
        
        // 只高亮部分连接
        ctx.beginPath();
        ctx.moveTo(hiddenLayer1[0].x - 15, hiddenLayer1[0].y);
        ctx.lineTo(inputLayer[0].x + 15, inputLayer[0].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(hiddenLayer1[1].x - 15, hiddenLayer1[1].y);
        ctx.lineTo(inputLayer[1].x + 15, inputLayer[1].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(hiddenLayer1[2].x - 15, hiddenLayer1[2].y);
        ctx.lineTo(inputLayer[2].x + 15, inputLayer[2].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
        
        ctx.beginPath();
        ctx.moveTo(hiddenLayer1[3].x - 15, hiddenLayer1[3].y);
        ctx.lineTo(inputLayer[3].x + 15, inputLayer[3].y);
        ctx.strokeStyle = '#32CD32';
        ctx.lineWidth = 2;
        ctx.stroke();
    }
}
// 全局错误/未处理 Promise 捕获：在页面上显示错误提示，方便调试图表不显示的问题
function showFatalError(message, detail) {
    try {
        let overlay = document.getElementById('__fatal_error_overlay__');
        if (!overlay) {
            overlay = document.createElement('div');
            overlay.id = '__fatal_error_overlay__';
            overlay.style.position = 'fixed';
            overlay.style.left = '12px';
            overlay.style.right = '12px';
            overlay.style.top = '12px';
            overlay.style.padding = '12px';
            overlay.style.background = 'rgba(220,53,69,0.95)';
            overlay.style.color = 'white';
            overlay.style.zIndex = 99999;
            overlay.style.borderRadius = '8px';
            overlay.style.fontFamily = 'monospace';
            overlay.style.whiteSpace = 'pre-wrap';
            document.body.appendChild(overlay);
        }
        overlay.textContent = '脚本运行错误：' + String(message) + (detail ? '\n\n' + String(detail) : '');
    } catch (e) {
        console.error('无法显示错误覆盖层', e);
    }
}

window.addEventListener('error', (evt) => {
    console.error('捕获到未处理的错误：', evt.error || evt.message, evt);
    showFatalError(evt.error || evt.message, evt.filename + ':' + evt.lineno + ':' + evt.colno);
});

window.addEventListener('unhandledrejection', (evt) => {
    console.error('捕获到未处理的 Promise 拒绝：', evt.reason);
    showFatalError('UnhandledPromiseRejection: ' + (evt.reason && evt.reason.message ? evt.reason.message : String(evt.reason)), evt.reason);
});

document.addEventListener('DOMContentLoaded', () => {
    /**
     * script.js 主入口
     * 功能：渲染左侧数据与拟合直线，右侧绘制代价函数 J(a,b)，并提供交互控件（滑块/输入/三种模式）。
     * 下面将把常量、DOM 元素、状态与工具函数分组，便于阅读与扩展。
     */

    // --- DOM 元素与全局参数 ---
    const sliderA = document.getElementById('slider-a');
    const sliderB = document.getElementById('slider-b');
    const sliderAValueDisplay = document.getElementById('slider-a-value');
    const sliderBValueDisplay = document.getElementById('slider-b-value');
    const funcAValueDisplay = document.getElementById('param-a-val');
    const funcBValueDisplay = document.getElementById('param-b-val');
    const game1Btn = document.getElementById('game1-btn');
    const game2Btn = document.getElementById('game2-btn');
    const freeBtn = document.getElementById('free-btn');
    const undoBtn = document.getElementById('undo-btn');
    const clearBtn = document.getElementById('clear-btn');
    const modeIndicator = document.getElementById('mode-indicator');
    const linearCanvas = document.getElementById('linearFunctionChart');
    const zoomInBtn = document.getElementById('zoom-in-btn');
    const zoomOutBtn = document.getElementById('zoom-out-btn');
    const resetZoomBtn = document.getElementById('reset-zoom-btn');

    // 参数状态（单一数据源）
    let paramA = parseFloat(sliderA.value);
    let paramB = parseFloat(sliderB.value);

    // 模式: 'auto' | 'game1' | 'game2' | 'free'
    let mode = 'game1';

    // 生成的数据点（可由游戏/自由模式修改）
    // 默认使用游戏1的数据点
    let dataPoints = [
        { x: 10, y: 10 },
        { x: 20, y: 20 },
        { x: 30, y: 30 },
        { x: 40, y: 40 },
        { x: 50, y: 50 }
    ];
    
    // 设置默认参数为游戏1的参数
    paramA = 2;
    paramB = 0;

    // 可视化放大因子（仅用于在图上把代价值放大以便观察）
    // 注：显示给用户的 currentJDisplay 使用真实值（未放大）
    const LOSS_SCALE = 10000;

    // 标志位：是否应该调整损失曲线的范围（用于控制Y轴和X轴调整）
    let shouldAdjustLossCurveRange = true;

    // 默认X轴范围配置
    const DEFAULT_X_RANGE = {
        min: -10,
        max: 10
    };

    function generateDataPoints(a, b, count) {
        const points = [];
        for (let i = 0; i < count; i++) {
            const x = Math.random() * 50; // x范围 0 到 50
            const noise = (Math.random() * 4) - 2; // -2到2的噪音
            const y = a * x + b + noise;
            points.push({ x: parseFloat(x.toFixed(2)), y: parseFloat(y.toFixed(2)) });
        }
        return points;
    }

    // --- 3. 初始化左侧图表 (线性函数) ---
    const ctxLinear = document.getElementById('linearFunctionChart').getContext('2d');
    const linearChart = new Chart(ctxLinear, {
        type: 'scatter', // 使用散点图来混合绘制数据点和直线
        data: {
            datasets: [{
                label: '模拟数据点',
                data: dataPoints,
                backgroundColor: 'rgba(75, 192, 192, 0.6)',
                pointRadius: 5,
                // 图例中显示为圆点
                pointStyle: 'circle',
            }, {
                label: '拟合直线 y = kx + b',
                data: [], // 动态生成
                borderColor: 'rgba(0, 123, 255, 1)', // 蓝色线条
                backgroundColor: 'rgba(0, 123, 255, 0.1)', // 半透明填充区域（模拟）
                type: 'line',
                fill: false, // 不填充区域
                pointRadius: 0, // 直线不需要数据点标记
                // 图例中显示为一条直线风格的标记
                pointStyle: 'line',
                tension: 0.1
            }, {
                label: '误差线',
                data: [], // 动态生成：每个点对应一条从数据点到拟合直线的虚线
                borderColor: 'rgba(255, 99, 132, 0.7)', // 红色虚线
                backgroundColor: 'rgba(255, 99, 132, 0.1)',
                type: 'line',
                fill: false,
                pointRadius: 0,
                borderDash: [5, 5], // 虚线样式
                pointStyle: 'line',
                borderWidth: 1,
                tension: 0 // 直线，不使用曲线
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            // 关闭动画以提高高频交互下的即时响应
            animation: { duration: 0 },
            scales: {
                x: {
                    type: 'linear',
                    position: 'bottom',
                    min: 0,
                    max: 50,
                    title: { display: true, text: 'x' },
                    grid: { color: 'rgba(200, 200, 200, 0.5)' }
                },
                y: {
                    min: 0,
                    max: 50,
                    title: { display: true, text: 'y' },
                    grid: { color: 'rgba(200, 200, 200, 0.5)' }
                }
            },
            plugins: {
                // 使用点样式显示图例标记（line / circle 等），并置顶显示
                legend: { 
                    position: 'top', 
                    labels: { 
                        usePointStyle: true 
                    } 
                },
                title: { 
                    display: false 
                }
            }
        }
    });

    function updateLinearChart(a, b) {
        // 生成直线数据点 (-10, y1) 到 (10, y2)
        const lineData = [
            { x: 0, y: a * 0 + b },
            { x: 50, y: a * 50 + b }
        ];
        linearChart.data.datasets[1].data = lineData;
        
        // 更新误差线数据（仅在自由探索模式下显示）
        updateErrorLines(a, b);
        
        linearChart.update();
    }
    
    // 更新误差线数据：为每个数据点绘制从点到拟合直线的虚线
    function updateErrorLines(a, b) {
        const errorLineData = [];
        
        // 只在自由探索模式下显示误差线
        if (mode === 'free' && dataPoints.length > 0) {
            for (const point of dataPoints) {
                const predictedY = a * point.x + b;
                // 添加从数据点到拟合直线的线段
                errorLineData.push({ x: point.x, y: point.y }); // 起点：数据点
                errorLineData.push({ x: point.x, y: predictedY }); // 终点：拟合直线上的点
                // 添加NaN以断开线段（Chart.js中NaN表示不连接的点）
                errorLineData.push(NaN);
            }
        }
        
        // 安全检查：确保误差线数据集存在
        if (linearChart && linearChart.data && linearChart.data.datasets && linearChart.data.datasets[2]) {
            linearChart.data.datasets[2].data = errorLineData;
        }
    }

    // --- 4. 初始化右侧图表 (损失函数) ---
    const ctxLoss = document.getElementById('lossFunctionChart').getContext('2d');
    const lossChart = new Chart(ctxLoss, {
        type: 'line',
        data: {
            datasets: [{
                    label: '均方误差曲线',
                    data: [], // 动态生成
                    borderColor: 'rgba(220, 53, 69, 1)', // 红色曲线
                    backgroundColor: 'rgba(220, 53, 69, 0.2)',
                    tension: 0.4,
                    fill: false, // 仅显示线，不填充
                    pointRadius: 0, // 曲线不显示数据点
                    pointStyle: 'line'
                },
                {
                    label: '均方误差当前值',
                    data: [{ x: paramA, y: calculateMSE(paramA, paramB, dataPoints) * LOSS_SCALE }],
                    backgroundColor: 'rgba(0, 123, 255, 1)',
                    pointRadius: 8,
                    type: 'scatter',
                    pointStyle: 'circle'
                }
            ]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            // 关闭动画以提高高频交互下的即时响应
            animation: { duration: 0 },
            scales: {
                x: {
                    type: 'linear',
                    title: { display: true, text: '参数 a 值' },
                    min: DEFAULT_X_RANGE.min,
                    max: DEFAULT_X_RANGE.max,
                },
                y: {
                    title: { display: true, text: '损失值' },
                    min: 0,
                    ticks: { display: false } // 隐藏 Y 轴数值刻度
                }
            },
            plugins: {
                // 使用点样式显示图例标记（line / circle 等），并置顶显示
                legend: { position: 'top', labels: { usePointStyle: true } },
                // 缩放插件配置：支持鼠标滚轮缩放与触屏捏合缩放，以及拖动平移
                zoom: {
                    zoom: {
                        wheel: { enabled: true },
                        pinch: { enabled: true },
                        mode: 'x' // 鼠标滚轮只缩放x轴
                    },
                    pan: {
                        enabled: true,
                        mode: 'xy' // 允许x和y轴平移
                    }
                },
                title: { display: false }
            }
        }
    });

    // ---------- 缩放 / 平移（按钮）功能实现 ----------
    // 缩放系数：factor > 1 表示放大（视图变窄），factor < 1 表示缩小（视图变宽）
    // axisMode: 'x' | 'y' | 'both'，决定缩放应用到哪个轴
    // factor >1 放大（范围变小），factor <1 缩小（范围变大）
    // 可选参数 centerX/centerY 表示以哪个数据值为缩放中心；如果未提供则使用最近的鼠标位置或轴中心
    function zoomLossChart(factor, axisMode = 'both', centerX = null, centerY = null) {
        // 从实际渲染的 scale 对象读取当前显示范围，兼容不同 Chart.js 版本
        const xScaleObj = lossChart.scales && lossChart.scales.x ? lossChart.scales.x : null;
        const yScaleObj = lossChart.scales && lossChart.scales.y ? lossChart.scales.y : null;
        const xMin = xScaleObj && typeof xScaleObj.min === 'number' ? xScaleObj.min : (lossChart.options.scales.x.min || -10);
        const xMax = xScaleObj && typeof xScaleObj.max === 'number' ? xScaleObj.max : (lossChart.options.scales.x.max || 10);
        const xRange = xMax - xMin;
        const yHasRange = yScaleObj && typeof yScaleObj.min === 'number' && typeof yScaleObj.max === 'number';
        const yMin = yHasRange ? yScaleObj.min : (lossChart.options.scales.y && lossChart.options.scales.y.min ? lossChart.options.scales.y.min : null);
        const yMax = yHasRange ? yScaleObj.max : (lossChart.options.scales.y && lossChart.options.scales.y.max ? lossChart.options.scales.y.max : null);
        const yRange = yHasRange ? (yMax - yMin) : null;

        // 如果没有提供 center，则尝试使用最近记录的画布鼠标位置
        if (centerX === null) {
            if (lastCanvasMouse.x !== null) centerX = lastCanvasMouse.x;
            else centerX = xMin + xRange / 2;
        }
        if (centerY === null && yHasRange) {
            if (lastCanvasMouse.y !== null) centerY = lastCanvasMouse.y;
            else centerY = yMin + yRange / 2;
        }

        if (axisMode === 'x' || axisMode === 'both') {
            const newXRange = xRange / factor;
            // 优先设置 options，然后触发 update，Chart.js 会把 options 同步到 scales
            if (!lossChart.options.scales) lossChart.options.scales = {};
            if (!lossChart.options.scales.x) lossChart.options.scales.x = {};
            lossChart.options.scales.x.min = centerX - newXRange / 2;
            lossChart.options.scales.x.max = centerX + newXRange / 2;
        }
        if ((axisMode === 'y' || axisMode === 'both') && yHasRange) {
            if (!lossChart.options.scales) lossChart.options.scales = {};
            if (!lossChart.options.scales.y) lossChart.options.scales.y = {};
            const newYRange = yRange / factor;
            lossChart.options.scales.y.min = centerY - newYRange / 2;
            lossChart.options.scales.y.max = centerY + newYRange / 2;
        }
        lossChart.update('none');
        
        // 缩放后重新计算曲线，实现"无限绘制"
        setTimeout(() => {
            computeLossCurve(paramB);
        }, 50);
    }

    function resetLossZoom() {
        // 重置为默认X轴范围
        lossChart.options.scales.x.min = DEFAULT_X_RANGE.min;
        lossChart.options.scales.x.max = DEFAULT_X_RANGE.max;
        // 重新计算曲线
        computeLossCurve(paramB);
    }

    // 点击缩放（以最近的画布鼠标位置为缩放中心，如果无则退化为轴中心）
    // 辅助：寻找当前代价曲线中的最低点（返回数据坐标）
    function findLossCurveMin() {
        try {
            const ds = lossChart.data && lossChart.data.datasets && lossChart.data.datasets[0] && lossChart.data.datasets[0].data;
            if (!ds || ds.length === 0) return { x: lastCanvasMouse.x !== null ? lastCanvasMouse.x : (lossChart.options.scales.x.min + lossChart.options.scales.x.max) / 2, y: lastCanvasMouse.y !== null ? lastCanvasMouse.y : (lossChart.options.scales.y.min || 0) };
            let minP = null;
            for (const p of ds) {
                if (!p || typeof p.y !== 'number') continue;
                if (minP === null || p.y < minP.y) minP = p;
            }
            if (!minP) return { x: lastCanvasMouse.x !== null ? lastCanvasMouse.x : (lossChart.options.scales.x.min + lossChart.options.scales.x.max) / 2, y: lastCanvasMouse.y !== null ? lastCanvasMouse.y : (lossChart.options.scales.y.min || 0) };
            return { x: minP.x, y: minP.y };
        } catch (err) {
            return { x: lastCanvasMouse.x !== null ? lastCanvasMouse.x : (lossChart.options.scales.x.min + lossChart.options.scales.x.max) / 2, y: lastCanvasMouse.y !== null ? lastCanvasMouse.y : (lossChart.options.scales.y.min || 0) };
        }
    }

    if (zoomInBtn) zoomInBtn.addEventListener('click', () => {
        const c = findLossCurveMin();
        zoomLossChart(1.2, 'both', c.x, c.y);
    });
    if (zoomOutBtn) zoomOutBtn.addEventListener('click', () => {
        const c = findLossCurveMin();
        zoomLossChart(1 / 1.2, 'both', c.x, c.y);
    });
    if (resetZoomBtn) resetZoomBtn.addEventListener('click', resetLossZoom);

    // 追踪画布上的鼠标位置（用于以鼠标为中心缩放）
    if (lossChart && lossChart.canvas) {
        lossChart.canvas.addEventListener('mousemove', (e) => {
            try {
                const rect = lossChart.canvas.getBoundingClientRect();
                const xPixel = e.clientX - rect.left;
                const yPixel = e.clientY - rect.top;
                lastCanvasMouse.x = lossChart.scales.x.getValueForPixel(xPixel);
                lastCanvasMouse.y = lossChart.scales.y.getValueForPixel(yPixel);
            } catch (err) {
                // scales 可能尚未准备好，忽略
            }
        });
    }

    // 在右图画布上按住并拖动直接平移（左键），仅在非自由模式下启用
    if (lossChart && lossChart.canvas) {
        lossChart.canvas.addEventListener('mousedown', (e) => {
            // 仅左键时开始平移（在自由模式也允许平移）
            if (e.button !== 0) return;
            startPan(e);
            e.preventDefault();
        });

        // 触屏支持：触摸开始记录位置，触摸移动触发平移
        lossChart.canvas.addEventListener('touchstart', (e) => {
            if (e.touches && e.touches.length === 1) {
                const t = e.touches[0];
                startPan(t);
                e.preventDefault();
            }
        }, { passive: false });

        lossChart.canvas.addEventListener('touchmove', (e) => {
            if (!panActive) return;
            if (e.touches && e.touches.length === 1) {
                const t = e.touches[0];
                handlePanMove(t);
                e.preventDefault();
            }
        }, { passive: false });
    }

    // 按住按钮拖动进行平移：当在按钮上 mousedown 时进入平移模式，
    // 在 mousemove 中根据鼠标在画布上的值变化移动 x 轴范围。
    let panActive = false;
    // 记录平移起始点的数值坐标（x/y）以及起始轴范围
    let panStartXVal = null;
    let panStartYVal = null;
    let panStartMinX = null;
    let panStartMaxX = null;
    let panStartMinY = null;
    let panStartMaxY = null;
    // 最近一次鼠标在 lossChart 画布上的数值坐标（用于以鼠标为缩放中心）
    let lastCanvasMouse = { x: null, y: null };
    // 用于优化平移性能的requestAnimationFrame ID
    let panUpdateRequestId = null;

    function getCanvasValueFromEvent(evt) {
        const rect = lossChart.canvas.getBoundingClientRect();
        const xPixel = (evt.clientX !== undefined) ? (evt.clientX - rect.left) : (evt.touches && evt.touches[0] && evt.touches[0].clientX - rect.left);
        const yPixel = (evt.clientY !== undefined) ? (evt.clientY - rect.top) : (evt.touches && evt.touches[0] && evt.touches[0].clientY - rect.top);
        const xVal = lossChart.scales.x.getValueForPixel(xPixel);
        const yVal = lossChart.scales.y.getValueForPixel(yPixel);
        return { xVal, yVal };
    }

    function startPan(evt) {
        panActive = true;
        const { xVal, yVal } = getCanvasValueFromEvent(evt);
        panStartXVal = xVal;
        panStartYVal = yVal;
        panStartMinX = lossChart.scales.x.min;
        panStartMaxX = lossChart.scales.x.max;
        panStartMinY = (typeof lossChart.scales.y.min === 'number') ? lossChart.scales.y.min : (lossChart.scales.y._startValue || 0);
        panStartMaxY = (typeof lossChart.scales.y.max === 'number') ? lossChart.scales.y.max : (lossChart.scales.y._endValue || (lossChart.scales.y.max || 1));
        document.body.style.cursor = 'grabbing';
    }

    function stopPan() {
        panActive = false;
        panStartXVal = panStartYVal = null;
        panStartMinX = panStartMaxX = panStartMinY = panStartMaxY = null;
        document.body.style.cursor = '';
        
        // 平移结束后重新计算曲线，实现"无限绘制"
        setTimeout(() => {
            computeLossCurve(paramB);
        }, 50);
    }

    function handlePanMove(evt) {
        // 更新 last mouse pos for zoom center
        const mv = getCanvasValueFromEvent(evt);
        lastCanvasMouse.x = mv.xVal;
        lastCanvasMouse.y = mv.yVal;
        if (!panActive) return;
        const curX = mv.xVal;
        const curY = mv.yVal;
        if (Number.isFinite(curX) && Number.isFinite(panStartXVal)) {
            const deltaX = panStartXVal - curX; // 值差
            const newMinX = panStartMinX + deltaX;
            const newMaxX = panStartMaxX + deltaX;
            lossChart.options.scales.x.min = newMinX;
            lossChart.options.scales.x.max = newMaxX;
        }
        if (Number.isFinite(curY) && Number.isFinite(panStartYVal)) {
            const deltaY = panStartYVal - curY; // 值差
            const newMinY = panStartMinY + deltaY;
            const newMaxY = panStartMaxY + deltaY;
            lossChart.options.scales.y.min = newMinY;
            lossChart.options.scales.y.max = newMaxY;
        }
        // 使用requestAnimationFrame来优化性能，避免卡顿
        // 添加简单的节流：只有当距离上次更新超过16ms（约60fps）时才更新
        if (!panUpdateRequestId) {
            panUpdateRequestId = requestAnimationFrame(() => {
                lossChart.update('none');
                panUpdateRequestId = null;
            });
        }
    }

    // 移除在缩放按钮上按住开始平移的行为，避免按钮 mousedown 导致以按钮位置作为平移起点
    // （保留按钮 click 事件用于缩放，按住拖动应仅在画布上进行）

    // 在 document 上监听移动与释放事件以完成平移
    window.addEventListener('mousemove', handlePanMove);
    window.addEventListener('mouseup', () => {
        if (panActive) stopPan();
    });

    // 计算代价函数 J(a, b)
    // 教材常用形式为 J(a,b) = (1/(2m)) * sum( (a*x_i + b - y_i)^2 )
    function calculateMSE(a, b, points) {
        let sumSquaredError = 0;
        for (const point of points) {
            const predictedY = a * point.x + b;
            const error = predictedY - point.y;
            sumSquaredError += error * error;
        }
        const m = points.length || 1;
        return sumSquaredError / (2 * m); // 返回 J(a,b)
    }

    // 计算并绘制完整的 J(a,b) 曲线（根据当前显示范围动态生成）
    function computeLossCurve(currentB, forceRange = null) {
        // 获取当前显示范围或使用强制范围
        let minA, maxA;
        if (forceRange && typeof forceRange.min === 'number' && typeof forceRange.max === 'number') {
            minA = forceRange.min;
            maxA = forceRange.max;
        } else {
            // 从图表中获取当前x轴范围
            const xScaleObj = lossChart.scales && lossChart.scales.x ? lossChart.scales.x : null;
            minA = xScaleObj && typeof xScaleObj.min === 'number' ? xScaleObj.min : -10;
            maxA = xScaleObj && typeof xScaleObj.max === 'number' ? xScaleObj.max : 10;
        }
        
        // 确保范围有效
        if (maxA - minA <= 0) {
            minA = -10;
            maxA = 10;
        }
        
        // 扩展计算范围，实现"继续绘制"效果：在当前可见范围的基础上增加20%的缓冲区
        // 这样当用户平移时，曲线会提前绘制，实现平滑过渡
        const rangeWidth = maxA - minA;
        const buffer = rangeWidth * 0.2; // 20%的缓冲区
        const extendedMinA = minA - buffer;
        const extendedMaxA = maxA + buffer;
        const extendedRangeWidth = extendedMaxA - extendedMinA;
        
        // 动态计算点数：根据范围大小调整，确保曲线平滑但不过度计算
        // 减少点数以提高性能：每单位10个点，最小200点，最大1500点
        const basePoints = Math.floor(extendedRangeWidth * 10);
        const approxPoints = Math.min(1500, Math.max(200, basePoints));
        const step = extendedRangeWidth / approxPoints;
        
        const lossData = [];
        let maxY = 0;
        // 使用更高效的循环，减少计算量
        for (let i = 0; i <= approxPoints; i++) {
            const a = extendedMinA + i * step;
            const mse = calculateMSE(a, currentB, dataPoints);
            const y = mse * LOSS_SCALE;
            lossData.push({ x: parseFloat(a.toFixed(5)), y });
            if (y > maxY) maxY = y;
        }

        // 计算端点的损失
        const lossAtMin = calculateMSE(extendedMinA, currentB, dataPoints) * LOSS_SCALE;
        const lossAtMax = calculateMSE(extendedMaxA, currentB, dataPoints) * LOSS_SCALE;
        maxY = Math.max(maxY, lossAtMin, lossAtMax);

        // 确保maxY至少为1，避免Y轴范围为0导致曲线不可见
        if (maxY < 1) maxY = 1;

        lossChart.data.datasets[0].data = lossData;

        // 如果需要调整损失曲线的范围（例如切换模式后）
        if (shouldAdjustLossCurveRange) {
            // 修改Y轴范围：让曲线不扁平，并且对准曲线最低值
            // 找到曲线的最低点（最小值）和最高点（最大值）
            let minLoss = Infinity;
            let maxLoss = 0;
            
            // 遍历所有损失数据点，找到最小值和最大值
            for (const point of lossData) {
                if (point.y < minLoss) minLoss = point.y;
                if (point.y > maxLoss) maxLoss = point.y;
            }
            
            // 确保找到有效值
            if (minLoss === Infinity) minLoss = 0;
            if (maxLoss === 0) maxLoss = 1;
            
            // 计算曲线的高度（最大值和最小值的差）
            let curveHeight = maxLoss - minLoss;
            
            // 如果曲线高度太小，设置最小高度为maxLoss的1.0倍，确保曲线不扁平
            const minCurveHeight = maxLoss * 1.0;
            if (curveHeight < minCurveHeight) {
                curveHeight = minCurveHeight;
            }
            
            // 设置y轴范围，以曲线最低点为中心，同时显示完整的曲线形状
            // 调整参数使V形更明显：进一步降低底部偏移，增加顶部高度
            const targetMinY = Math.max(0, minLoss - curveHeight * 0.05); // 进一步减少偏移，让最低点更靠近底部
            const targetMaxY = targetMinY + curveHeight * 0.5; // 进一步增加高度，让开口更大
            
            // 确保范围合理
            if (!isNaN(targetMinY) && !isNaN(targetMaxY) && targetMaxY > targetMinY) {
                lossChart.options.scales.y.min = targetMinY;
                lossChart.options.scales.y.max = targetMaxY;
            } else {
                // 如果计算无效，使用默认的合理范围
                lossChart.options.scales.y.min = 0;
                lossChart.options.scales.y.max = maxLoss * 1.5;
            }

            let adjustedXForFreeMode = false;
            // 在自由模式下，根据数据点调整X轴范围以显示相关部分
            if (mode === 'free' && dataPoints.length >= 2) {
                // 计算最小二乘估计的斜率
                let sumX = 0, sumY = 0, sumXY = 0, sumXX = 0;
                for (const pt of dataPoints) {
                    sumX += pt.x;
                    sumY += pt.y;
                    sumXY += pt.x * pt.y;
                    sumXX += pt.x * pt.x;
                }
                const n = dataPoints.length;
                const xMean = sumX / n;
                const yMean = sumY / n;
                const slope = (sumXY - n * xMean * yMean) / (sumXX - n * xMean * xMean);
                // 如果slope是NaN或Infinity，使用默认范围
                if (isFinite(slope)) {
                    // 设置X轴范围为中心在slope，宽度为10
                    const rangeWidth = 10;
                    const targetMinX = slope - rangeWidth / 2;
                    const targetMaxX = slope + rangeWidth / 2;
                    // 限制在滑块范围内
                    const sliderAMin = parseFloat(sliderA.min || -10);
                    const sliderAMax = parseFloat(sliderA.max || 10);
                    const clampedMinX = Math.max(sliderAMin, targetMinX);
                    const clampedMaxX = Math.min(sliderAMax, targetMaxX);
                    // 确保范围有效
                    if (clampedMaxX > clampedMinX) {
                        lossChart.options.scales.x.min = clampedMinX;
                        lossChart.options.scales.x.max = clampedMaxX;
                        adjustedXForFreeMode = true;
                    }
                }
            }

            // 调整X轴范围，增加边距，让曲线不碰到左右边界
            // 如果没有在自由模式下调整过X轴，则使用原来的逻辑
            if (!adjustedXForFreeMode) {
                // 计算当前损失数据点的X范围（已经包含20%缓冲区）
                const dataRangeX = extendedMaxA - extendedMinA;
                const xMargin = dataRangeX * 0.01; // 15%的边距
                const targetMinX = extendedMinA - xMargin;
                const targetMaxX = extendedMaxA + xMargin;
                
                // 确保X轴范围合理
                if (!isNaN(targetMinX) && !isNaN(targetMaxX) && targetMaxX > targetMinX) {
                    lossChart.options.scales.x.min = targetMinX;
                    lossChart.options.scales.x.max = targetMaxX;
                }
                // 否则保持之前的范围（由DEFAULT_X_RANGE或当前缩放范围决定）
            }
            
            shouldAdjustLossCurveRange = false; // 标记为已调整过
        }
        // 后续绘制时，保持Y轴范围完全不变（不自动调整）
        // 这样在拖动时Y轴不会改变，避免"开口变大"问题
        
        lossChart.update('none'); // 使用'none'避免动画重置
    }

    // 仅更新当前 J(a) 的蓝点位置（滑块移动时调用），不改变曲线数据
    function updateCurrentJPoint(currentA, currentB) {
        // 直接计算当前 J(a) 并更新蓝点（比插值更稳定、快速）
        const currentLoss = calculateMSE(currentA, currentB, dataPoints) * LOSS_SCALE;
        if (lossChart.data.datasets[1]) {
            lossChart.data.datasets[1].data = [{ x: currentA, y: currentLoss }];
            // 只在动画帧中更新渲染以保证高频率输入时平滑
            lossChart.update();
        }
    }

    // 使用 requestAnimationFrame 节流蓝点更新，避免快速改变 a 时更新跟不上渲染
    let pendingJRAF = false;
    function scheduleCurrentJUpdate() {
        if (pendingJRAF) return;
        pendingJRAF = true;
        requestAnimationFrame(() => {
            pendingJRAF = false;
            updateCurrentJPoint(paramA, paramB);
        });
    }

    // ---------- 辅助函数：集中管理参数更新与 UI 同步 ----------
    // 通过 setParamA / setParamB 统一修改参数并同步所有相关控件与视图更新。
    function setParamA(newA, { syncSlider = true, syncInput = true } = {}) {
        if (!Number.isFinite(newA)) return;
        paramA = newA;
        if (syncSlider) sliderA.value = paramA;
        if (syncInput) sliderAValueDisplay.value = paramA.toFixed(1);
        updateInterface();
    }

    // 统一设置参数 b，并同步滑块/输入以及触发与 b 相关的重绘
    function setParamB(newB, { syncSlider = true, syncInput = true } = {}) {
        if (!Number.isFinite(newB)) return;
        paramB = newB;
        if (syncSlider) sliderB.value = paramB;
        if (syncInput) sliderBValueDisplay.value = paramB.toFixed(1);
        // b 改变会影响整个损失曲线，需要重新计算完整曲线
        computeLossCurve(paramB);
        updateInterface();
    }

    // 设置/替换数据点集合，并更新左图与损失曲线
    function setDataPoints(newPoints) {
        if (!Array.isArray(newPoints)) return;
        dataPoints = newPoints.slice();
        // 更新左图数据集
        if (linearChart && linearChart.data && linearChart.data.datasets && linearChart.data.datasets[0]) {
            linearChart.data.datasets[0].data = dataPoints;
            linearChart.update('none');
        }
        // 数据改变需要重新计算损失曲线并刷新视图
        // 对于游戏模式，使用默认X范围，避免范围不断扩大
        const forceRange = (mode === 'game1' || mode === 'game2') ? DEFAULT_X_RANGE : null;
        computeLossCurve(paramB, forceRange);
        // 更新误差线
        updateErrorLines(paramA, paramB);
        updateInterface();
    }

    function setModeIndicator(text) {
        modeIndicator.textContent = text;
    }

    // 根据当前模式显示或隐藏自由模式的按钮（上一步 / 清屏）
    function updateFreeControlsVisibility() {
        try {
            if (undoBtn) undoBtn.style.display = (mode === 'free') ? '' : 'none';
            if (clearBtn) clearBtn.style.display = (mode === 'free') ? '' : 'none';
        } catch (e) {
            // ignore
        }
    }

    game1Btn.addEventListener('click', () => {
        mode = 'game1';
        // 设置参数 a=2, b=0 并同步滑块与输入框（通过辅助函数统一处理）
        setParamA(2);
        setParamB(0);
        // 切换到游戏1时允许调整损失曲线范围
        shouldAdjustLossCurveRange = true;
        // 重置X轴范围为默认值，确保不同游戏模式下a的显示比例一致
        lossChart.options.scales.x.min = DEFAULT_X_RANGE.min;
        lossChart.options.scales.x.max = DEFAULT_X_RANGE.max;
        const pts = [
            { x: 10, y: 10 },
            { x: 20, y: 20 },
            { x: 30, y: 30 },
            { x: 40, y: 40 },
            { x: 50, y: 50 }
        ];
        setDataPoints(pts);
        setModeIndicator('游戏1');
        linearCanvas.style.cursor = 'default';
        updateFreeControlsVisibility();
    });

    game2Btn.addEventListener('click', () => {
        mode = 'game2';
        // 设置参数 a=3, b=0 并同步滑块与输入框（通过辅助函数统一处理）
        setParamA(3);
        setParamB(0);
        // 切换到游戏2时允许调整损失曲线范围
        shouldAdjustLossCurveRange = true;
        // 重置X轴范围为默认值，确保不同游戏模式下a的显示比例一致
        lossChart.options.scales.x.min = DEFAULT_X_RANGE.min;
        lossChart.options.scales.x.max = DEFAULT_X_RANGE.max;
        // 生成具有趋势的随机点：y = 0.6*x + 随机噪声
        const pts = [];
        for (let i = 0; i <= 5; i++) {
            const x = i * 10;
            // 基础趋势：y = 0.6*x
            const baseY = 0.6 * x;
            // 添加随机噪声：-10 到 10 之间的随机值
            const noise = (Math.random() * 20) - 10;
            const y = parseFloat(Math.max(0, Math.min(50, baseY + noise)).toFixed(2));
            pts.push({ x, y });
        }
        setDataPoints(pts);
        setModeIndicator('游戏2');
        linearCanvas.style.cursor = 'default';
        updateFreeControlsVisibility();
    });


    freeBtn.addEventListener('click', () => {
        mode = 'free';
        // 切换到自由探索模式时允许调整损失曲线范围
        shouldAdjustLossCurveRange = true;
        // 重置X轴范围为默认值，确保自由模式从标准范围开始
        lossChart.options.scales.x.min = DEFAULT_X_RANGE.min;
        lossChart.options.scales.x.max = DEFAULT_X_RANGE.max;
        // 清空当前点，用户自行点击添加
        setDataPoints([]);
        setModeIndicator('自由探索模式：点击左图添加点');
        linearCanvas.style.cursor = 'crosshair';
        updateFreeControlsVisibility();
    });

    // 撤销上一步（仅在自由模式下有效）：删除最后一个点
    if (undoBtn) {
        undoBtn.addEventListener('click', () => {
            if (mode !== 'free') return;
            if (dataPoints.length === 0) return;
            dataPoints.pop();
            linearChart.data.datasets[0].data = dataPoints;
            // 在自由模式下，数据点变化后需要调整损失曲线的范围以确保可见
            shouldAdjustLossCurveRange = true;
            // 重新计算损失曲线并更新界面
            computeLossCurve(paramB);
            updateInterface();
        });
    }

    // 清屏并重置（仅在自由模式下生效）：清空点并重置参数 a/b
    if (clearBtn) {
        clearBtn.addEventListener('click', () => {
            if (mode !== 'free') return;
            // 清空点
            setDataPoints([]);
            // 重置参数为初始默认值
            setParamA(parseFloat(sliderA.getAttribute('value') || 1.0));
            setParamB(parseFloat(sliderB.getAttribute('value') || 0.0));
            // 重新计算并更新
            computeLossCurve(paramB);
            updateInterface();
        });
    }

    // 左图点击添加点（仅在自由模式启用）
    // 用于防止双击后触发点击事件的标志
    let ignoreNextClick = false;
    let lastClickTime = 0;
    let clickTimeout = null;
    
    linearCanvas.addEventListener('click', (evt) => {
        if (mode !== 'free') return;
        if (ignoreNextClick) {
            ignoreNextClick = false;
            return;
        }
        
        const currentTime = Date.now();
        const timeSinceLastClick = currentTime - lastClickTime;
        
        // 如果是双击后的单击，忽略
        if (timeSinceLastClick < 350) {
            return;
        }
        
        // 获取点击位置
        const rect = linearCanvas.getBoundingClientRect();
        const xPixel = evt.clientX - rect.left;
        const yPixel = evt.clientY - rect.top;
        const xVal = linearChart.scales.x.getValueForPixel(xPixel);
        const yVal = linearChart.scales.y.getValueForPixel(yPixel);
        if (Number.isNaN(xVal) || Number.isNaN(yVal)) return;
        
        // 在自由模式下，允许在任意位置打点，包括直线上，因此不检查距离拟合直线的距离
        // 仅在非自由模式下检查距离拟合直线太近的情况
        if (mode !== 'free') {
            // 检查点击位置是否距离拟合直线太近（小于12像素）
            const predictedY = paramA * xVal + paramB;
            const predictedYPixel = linearChart.scales.y.getPixelForValue(predictedY);
            const dy = Math.abs(predictedYPixel - yPixel);
            
            // 如果距离直线太近，不允许打点
            if (dy < 12) {
                return;
            }
        }
        
        // 限制在 0..50 范围内并保留两位小数
        const xR = parseFloat(Math.max(0, Math.min(50, xVal)).toFixed(2));
        const yR = parseFloat(Math.max(0, Math.min(50, yVal)).toFixed(2));
        
        // 检查是否已存在相同x值的点（确保一个x对应一个y）
        const existingIndex = dataPoints.findIndex(point => Math.abs(point.x - xR) < 0.01);
        if (existingIndex !== -1) {
            // 如果已存在相同x值的点，更新该点的y值
            dataPoints[existingIndex].y = yR;
        } else {
            // 否则添加新点
            dataPoints.push({ x: xR, y: yR });
        }
        
        linearChart.data.datasets[0].data = dataPoints;
        // 在自由模式下，数据点变化后需要调整损失曲线的范围以确保可见
        shouldAdjustLossCurveRange = true;
        // 数据点变化后需要重新计算曲线并更新界面（包含当前 J 值与蓝点）
        computeLossCurve(paramB);
        updateInterface();
        
        // 记录点击时间
        lastClickTime = currentTime;
    });

    // --- 在左图上拖动以旋转拟合直线（绕 x=0 的截距 b 旋转） ---
    let isDraggingLine = false;

    function getMouseChartValues(evt) {
        const rect = linearCanvas.getBoundingClientRect();
        const xPixel = evt.clientX - rect.left;
        const yPixel = evt.clientY - rect.top;
        const xVal = linearChart.scales.x.getValueForPixel(xPixel);
        const yVal = linearChart.scales.y.getValueForPixel(yPixel);
        return { xPixel, yPixel, xVal, yVal };
    }

    linearCanvas.addEventListener('mousedown', (evt) => {
        // 检查点击是否靠近拟合直线（所有模式都适用）
        const { xVal, yVal, xPixel, yPixel } = getMouseChartValues(evt);
        if (Number.isNaN(xVal) || Number.isNaN(yVal)) return;

        // 计算拟合直线在该 x 的预测 y
        const predictedY = paramA * xVal + paramB;
        // 将预测 y 转为像素，比较垂直距离
        const predictedYPixel = linearChart.scales.y.getPixelForValue(predictedY);
        const dy = Math.abs(predictedYPixel - yPixel);
        // 若点击点离直线像素距离小于阈值，则启用拖动
        if (dy < 10) {
            isDraggingLine = true;
            linearCanvas.style.cursor = 'grabbing';
            // 阻止默认行为，避免与添加点的功能冲突
            evt.preventDefault();
        }
    });

    window.addEventListener('mousemove', (evt) => {
        if (!isDraggingLine) return;
        const { xVal, yVal } = getMouseChartValues(evt);
        if (Number.isNaN(xVal) || Number.isNaN(yVal)) return;

        // 以截距 b (x=0) 为旋转点，新的 a 由 (y - b)/x 给出；若 x 接近 0，使用小偏移以避免除零
        const eps = 1e-6;
        const safeX = Math.abs(xVal) < eps ? Math.sign(xVal) * eps || 1e-3 : xVal;
        const newA = (yVal - paramB) / safeX;

        // 限制 newA 在滑块范围内并使用 setParamA 统一同步
        const clampedA = Math.max(parseFloat(sliderA.min), Math.min(parseFloat(sliderA.max), newA));
        setParamA(clampedA);
    });

    window.addEventListener('mouseup', () => {
        if (isDraggingLine) {
            isDraggingLine = false;
            linearCanvas.style.cursor = '';
        }
    });
    // 双击左图：若双击位置靠近拟合直线，则进入“拖动改变 b”模式（双击后移动鼠标上下改变 b）
    let isDraggingB = false;
    let dragBStartYVal = null;
    let dragBStartB = null;
    let isProcessingDblClick = false;

    linearCanvas.addEventListener('dblclick', (evt) => {
        // 防止重复处理
        if (isProcessingDblClick) return;
        isProcessingDblClick = true;
        
        const { xVal, yVal, xPixel, yPixel } = getMouseChartValues(evt);
        if (Number.isNaN(xVal) || Number.isNaN(yVal)) {
            isProcessingDblClick = false;
            return;
        }
        // 计算拟合直线在该 x 的预测 y
        const predictedY = paramA * xVal + paramB;
        const predictedYPixel = linearChart.scales.y.getPixelForValue(predictedY);
        const dy = Math.abs(predictedYPixel - yPixel);
        // 若双击位置离直线像素距离小于阈值，则开始拖动以改变 b
        if (dy < 12) {
            isDraggingB = true;
            // 记录起始数据 y 值（基于点击像素）以及当前 b
            dragBStartYVal = yVal;
            dragBStartB = paramB;
            linearCanvas.style.cursor = 'ns-resize';
            setModeIndicator('拖动以改变 b：上下移动，然后释放');
            // 设置标志，防止单击事件触发
            ignoreNextClick = true;
            // 阻止事件冒泡，避免与其他事件冲突
            evt.preventDefault();
            evt.stopPropagation();
        }
        
        // 重置标志
        setTimeout(() => {
            isProcessingDblClick = false;
        }, 100);
    });

    // 在全局监听鼠标移动以在拖动 b 时更新值
    window.addEventListener('mousemove', (evt) => {
        if (!isDraggingB) return;
        try {
            const { xVal, yVal } = getMouseChartValues(evt);
            if (Number.isNaN(yVal)) return;
            const deltaY = yVal - dragBStartYVal; // 数据空间的 y 变化
            const newB = dragBStartB + deltaY;
            // 限制 newB 在 sliderB 范围内并实时更新
            const bMin = parseFloat(sliderB.min || -100);
            const bMax = parseFloat(sliderB.max || 100);
            const clampedB = Math.max(bMin, Math.min(bMax, newB));
            setParamB(clampedB);
        } catch (err) {
            // ignore
        }
    });

    // 在 mouseup 时结束 b 的拖动模式
    let mouseUpHandled = false;
    window.addEventListener('mouseup', (evt) => {
        if (mouseUpHandled) return;
        mouseUpHandled = true;
        
        if (isDraggingB) {
            isDraggingB = false;
            dragBStartYVal = null;
            dragBStartB = null;
            linearCanvas.style.cursor = '';
            setModeIndicator('');
            // 阻止事件冒泡
            evt.preventDefault();
            evt.stopPropagation();
        }
        
        // 重置标志
        setTimeout(() => {
            mouseUpHandled = false;
        }, 50);
    }, true); // 使用捕获阶段确保先执行

    // --- 5. 交互控制与联动机制 ---
    function updateInterface() {
        // 更新滑块旁边的数值显示（输入框）
        sliderAValueDisplay.value = paramA.toFixed(1);
        sliderBValueDisplay.value = paramB.toFixed(1);

        // 更新顶部的函数公式显示
        funcAValueDisplay.textContent = paramA.toFixed(1);
        funcBValueDisplay.textContent = paramB.toFixed(1);

        // 当前代价文本显示已按要求移除（不再更新 DOM 中的 J 值）

        // 更新两个图表：线性图与当前 J 点（曲线不动）
        updateLinearChart(paramA, paramB);
        // 使用 scheduleCurrentJUpdate 在下一帧更新蓝点，保证高频输入时平滑
        scheduleCurrentJUpdate();
    }

    sliderA.addEventListener('input', (event) => {
        setParamA(parseFloat(event.target.value));
    });

    sliderB.addEventListener('input', (event) => {
        setParamB(parseFloat(event.target.value));
    });

    // 数字输入框支持直接输入 a/b 并保持与滑块同步
    if (sliderAValueDisplay) {
        sliderAValueDisplay.addEventListener('input', (e) => {
            const v = parseFloat(e.target.value);
            if (!Number.isNaN(v)) {
                setParamA(v);
            }
        });
    }

    if (sliderBValueDisplay) {
        sliderBValueDisplay.addEventListener('input', (e) => {
            const v = parseFloat(e.target.value);
            if (!Number.isNaN(v)) {
                setParamB(v);
            }
        });
    }

    // 页面加载时进行首次渲染
    updateInterface();
    // 首次计算损失曲线
    computeLossCurve(paramB);
    // 初始化自由模式控件的可见性
    updateFreeControlsVisibility();
});

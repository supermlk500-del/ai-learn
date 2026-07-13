// 页面加载完成后初始化
window.onload = function() {
    // 初始化游戏1的神经网络
    drawTermsNetwork();
    
    // 初始化游戏1的填空题
    initFillBlanks();
};

// 游戏1：绘制术语网络
function drawTermsNetwork() {
    const canvas = document.getElementById('terms-canvas');
    const ctx = canvas.getContext('2d');
    const width = canvas.width;
    const height = canvas.height;
    
    // 清空画布
    ctx.clearRect(0, 0, width, height);
    
    // 网络配置
    const inputNeurons = 4;
    const hiddenNeurons1 = 3;
    const hiddenNeurons2 = 3;
    const hiddenNeurons3 = 3;
    const outputNeurons = 2;
    
    // 计算各层位置
    const layers = [inputNeurons, hiddenNeurons1, hiddenNeurons2, hiddenNeurons3, outputNeurons];
    const layerCount = layers.length;
    const layerWidth = width / (layerCount + 1);
    
    // 存储神经元位置
    const neuronPositions = [];
    
    // 绘制各层神经元
    for (let layerIndex = 0; layerIndex < layerCount; layerIndex++) {
        const neuronCount = layers[layerIndex];
        const layerX = (layerIndex + 1) * layerWidth;
        
        // 计算神经元垂直间距
        const neuronSpacing = height / (neuronCount + 1);
        const positions = [];
        
        // 绘制神经元
        for (let neuronIndex = 0; neuronIndex < neuronCount; neuronIndex++) {
            const neuronY = (neuronIndex + 1) * neuronSpacing;
            positions.push({ x: layerX, y: neuronY });
            
            // 绘制神经元圆圈
            ctx.beginPath();
            ctx.arc(layerX, neuronY, 20, 0, 2 * Math.PI);
            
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
        
        neuronPositions.push(positions);
    }
    
    // 绘制连接线和权重
    for (let layerIndex = 0; layerIndex < layerCount - 1; layerIndex++) {
        const currentLayerPositions = neuronPositions[layerIndex];
        const nextLayerPositions = neuronPositions[layerIndex + 1];
        
        for (let currentNeuron = 0; currentNeuron < currentLayerPositions.length; currentNeuron++) {
            const currentPos = currentLayerPositions[currentNeuron];
            
            for (let nextNeuron = 0; nextNeuron < nextLayerPositions.length; nextNeuron++) {
                const nextPos = nextLayerPositions[nextNeuron];
                
                // 绘制连接线
                ctx.beginPath();
                ctx.moveTo(currentPos.x + 20, currentPos.y);
                ctx.lineTo(nextPos.x - 20, nextPos.y);
                ctx.strokeStyle = '#666';
                ctx.lineWidth = 1;
                ctx.stroke();
                
                // 生成随机权重
                const weight = (Math.random() * 0.8 + 0.1).toFixed(3);
                
                // 计算权重文本位置
                const textX = (currentPos.x + nextPos.x) / 2;
                const textY = (currentPos.y + nextPos.y) / 2;
                
                // 绘制权重文本
                ctx.fillStyle = '#333';
                ctx.font = '12px Arial';
                ctx.textAlign = 'center';
                ctx.textBaseline = 'middle';
                ctx.fillText(weight, textX, textY);
            }
        }
    }
}

// 初始化填空题
function initFillBlanks() {
    const fillBlanks = document.querySelectorAll('.fill-blank');
    
    fillBlanks.forEach(blank => {
        // 创建输入框
        const input = document.createElement('input');
        input.type = 'text';
        input.placeholder = '请输入';
        input.maxLength = 4;
        
        // 清空空白处内容并添加输入框
        blank.textContent = '';
        blank.appendChild(input);
        
        // 添加输入事件监听
        input.addEventListener('blur', function() {
            checkAnswer(blank, this.value);
        });
        
        input.addEventListener('keypress', function(e) {
            if (e.key === 'Enter') {
                checkAnswer(blank, this.value);
            }
        });
    });
}

// 检查答案
function checkAnswer(blank, userAnswer) {
    const correctAnswer = blank.dataset.correct;
    const feedbackDiv = document.getElementById('game1-feedback');
    
    if (userAnswer.trim() === correctAnswer) {
        // 答案正确
        blank.style.borderColor = '#28a745';
        blank.style.backgroundColor = '#d4edda';
        feedbackDiv.textContent = '回答正确！';
        feedbackDiv.className = 'game1-feedback correct';
    } else if (userAnswer.trim() !== '') {
        // 答案错误
        blank.style.borderColor = '#dc3545';
        blank.style.backgroundColor = '#f8d7da';
        feedbackDiv.textContent = '回答错误，请重试！';
        feedbackDiv.className = 'game1-feedback incorrect';
    } else {
        // 输入框为空
        blank.style.borderColor = '#667eea';
        blank.style.backgroundColor = '';
        feedbackDiv.textContent = '';
        feedbackDiv.className = 'game1-feedback';
    }
    
    // 检查是否所有题目都已正确回答
    checkAllAnswers();
}

// 检查是否所有题目都已正确回答
function checkAllAnswers() {
    const fillBlanks = document.querySelectorAll('.fill-blank');
    let allCorrect = true;
    
    fillBlanks.forEach(blank => {
        const input = blank.querySelector('input');
        const userAnswer = input.value.trim();
        const correctAnswer = blank.dataset.correct;
        
        if (userAnswer !== correctAnswer) {
            allCorrect = false;
        }
    });
    
    if (allCorrect) {
        const feedbackDiv = document.getElementById('game1-feedback');
        feedbackDiv.textContent = '恭喜！所有题目都回答正确！';
        feedbackDiv.className = 'game1-feedback correct';
    }
}
(function () {
  const serviceBase = '/game-services/face'
  const experimentId = new URLSearchParams(location.search).get('platformSession') || crypto.randomUUID()
  const labels = new Map()
  const status = document.getElementById('status')
  const datasetList = document.getElementById('dataset-list')
  const trainButton = document.getElementById('train')
  const recognizeButton = document.getElementById('recognize')
  const result = document.getElementById('result')

  function setStep(step) {
    document.querySelectorAll('.step').forEach(function (item) {
      item.classList.toggle('active', Number(item.dataset.step) === step)
    })
  }

  function renderDatasets() {
    if (!labels.size) {
      datasetList.textContent = '尚未添加训练样本'
    } else {
      datasetList.textContent = Array.from(labels.entries())
        .map(function (entry) { return entry[0] + '：' + entry[1] + ' 张' })
        .join('；')
    }
    trainButton.disabled = labels.size < 2
  }

  async function request(path, options) {
    const response = await fetch(serviceBase + path, options)
    const payload = await response.json().catch(function () { return {} })
    if (!response.ok) throw new Error(payload.detail || payload.message || '服务请求失败')
    return payload
  }

  document.getElementById('upload').addEventListener('click', async function () {
    const label = document.getElementById('label').value.trim()
    const files = document.getElementById('dataset-files').files
    if (!label || !files.length) {
      status.textContent = '请填写人物名称并选择训练图片。'
      return
    }
    const data = new FormData()
    data.append('experiment_id', experimentId)
    data.append('label', label)
    Array.from(files).forEach(function (file) { data.append('files', file) })
    status.textContent = '正在处理训练图片...'
    try {
      const payload = await request('/api/datasets', { method: 'POST', body: data })
      labels.set(label, payload.accepted)
      renderDatasets()
      status.textContent = '训练样本已保存。'
      if (window.PlatformGame) window.PlatformGame.progress(35, { labels: labels.size })
    } catch (error) {
      status.textContent = error.message
    }
  })

  trainButton.addEventListener('click', async function () {
    setStep(2)
    trainButton.disabled = true
    status.textContent = '正在训练本次实验模型...'
    try {
      const data = new FormData()
      data.append('experiment_id', experimentId)
      const payload = await request('/api/train', { method: 'POST', body: data })
      status.textContent = '训练完成，共使用 ' + payload.sample_count + ' 张有效人脸。'
      recognizeButton.disabled = false
      setStep(3)
      if (window.PlatformGame) window.PlatformGame.progress(70, { samples: payload.sample_count })
    } catch (error) {
      status.textContent = error.message
      trainButton.disabled = false
    }
  })

  recognizeButton.addEventListener('click', async function () {
    const file = document.getElementById('test-file').files[0]
    if (!file) {
      status.textContent = '请选择一张测试图片。'
      return
    }
    const data = new FormData()
    data.append('experiment_id', experimentId)
    data.append('file', file)
    status.textContent = '正在识别人脸...'
    try {
      const payload = await request('/api/recognize', { method: 'POST', body: data })
      result.classList.add('success')
      result.textContent = '识别结果：' + payload.label + '，置信度 ' + Math.round(payload.confidence * 100) + '%'
      status.textContent = '识别成功，本次实验已完成。'
      if (window.PlatformGame) {
        window.PlatformGame.complete({
          score: 100,
          evidence: {
            completion: 'recognition-success',
            label: payload.label,
            confidence: payload.confidence
          }
        })
      }
    } catch (error) {
      result.classList.remove('success')
      result.textContent = error.message
      status.textContent = '请补充更清晰的样本后重试。'
    }
  })

  request('/health')
    .then(function () { status.textContent = '人脸识别服务已连接。' })
    .catch(function () { status.textContent = '人脸识别服务未启动，请联系管理员。' })
  renderDatasets()
})()

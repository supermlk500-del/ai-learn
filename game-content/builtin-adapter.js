(function () {
  const script = document.currentScript
  const mode = script && script.dataset ? script.dataset.mode : 'guided'
  const startedAt = Date.now()
  let interactions = 0
  let objectiveReady = false
  let finished = false
  let actionButton
  let statusText
  let linearMode = 'game1'
  const linearObjectives = { game1: false, game2: false }

  const manualTargets = {
    builder: 4,
    embedding: 5
  }

  function markReady(message) {
    if (objectiveReady || finished) return
    objectiveReady = true
    if (statusText) statusText.textContent = message || '学习目标已完成'
    if (actionButton) actionButton.disabled = false
  }

  function finish(score, evidence) {
    if (finished || !window.PlatformGame) return
    finished = true
    if (statusText) statusText.textContent = '成绩已提交到学习平台'
    if (actionButton) actionButton.disabled = true
    window.PlatformGame.complete({
      score: score || 100,
      evidence: { mode, interactions, ...(evidence || {}) }
    })
  }

  function linearStatusMessage() {
    const completed = Number(linearObjectives.game1) + Number(linearObjectives.game2)
    if (completed === 2) return '两个拟合任务均已完成，正在提交成绩'
    if (!linearObjectives.game1) return '任务 0/2：游戏1中将参数调到 a=1、b=0'
    return '任务 1/2：游戏2中将参数 a 调到约 0.6'
  }

  function inspectLinearObjective() {
    const aInput = document.getElementById('slider-a-value') || document.getElementById('slider-a')
    const bInput = document.getElementById('slider-b-value') || document.getElementById('slider-b')
    const a = Number(aInput && aInput.value)
    const b = Number(bInput && bInput.value)
    if (!Number.isFinite(a) || !Number.isFinite(b)) return

    let changed = false
    if (linearMode === 'game1' && Math.abs(a - 1) <= 0.11 && Math.abs(b) <= 0.11) {
      changed = !linearObjectives.game1
      linearObjectives.game1 = true
    }
    if (linearMode === 'game2' && Math.abs(a - 0.6) <= 0.11 && Math.abs(b) <= 10) {
      changed = !linearObjectives.game2
      linearObjectives.game2 = true
    }
    if (!changed) return

    const completed = Number(linearObjectives.game1) + Number(linearObjectives.game2)
    const percent = completed * 50
    if (statusText) statusText.textContent = linearStatusMessage()
    if (window.PlatformGame) {
      window.PlatformGame.progress(percent, {
        objectives: { ...linearObjectives },
        parameters: { a, b }
      })
    }
    if (completed === 2) {
      finish(100, {
        completion: 'both-regression-objectives',
        objectives: { ...linearObjectives }
      })
    }
  }

  function createStatus() {
    const panel = document.createElement('div')
    panel.setAttribute('aria-label', '平台学习任务')
    panel.style.cssText = [
      'position:fixed', 'right:16px', 'bottom:16px', 'z-index:2147483647',
      'display:flex', 'align-items:center', 'gap:10px', 'max-width:360px',
      'padding:10px 12px', 'background:rgba(255,255,255,.96)',
      'border:1px solid #dbe3ee', 'box-shadow:0 8px 24px rgba(15,23,42,.12)',
      'font:14px/1.4 system-ui,sans-serif', 'color:#334155'
    ].join(';')
    statusText = document.createElement('span')
    statusText.textContent = mode === 'linear' ? linearStatusMessage() : '完成游戏目标后可提交成绩'
    actionButton = document.createElement('button')
    actionButton.type = 'button'
    actionButton.textContent = '完成学习'
    actionButton.disabled = true
    actionButton.style.cssText = 'border:0;padding:7px 12px;background:#2563eb;color:white;font-weight:600;cursor:pointer'
    actionButton.addEventListener('click', function () {
      if (objectiveReady) finish(85, { completion: 'guided-interaction' })
    })
    if (mode === 'linear') actionButton.hidden = true
    panel.append(statusText, actionButton)
    document.body.appendChild(panel)
  }

  function inspectObjective() {
    if (finished) return
    if (mode === 'linear') {
      inspectLinearObjective()
      return
    }
    if (mode === 'terms') {
      const feedback = document.getElementById('game1-feedback')
      if (feedback && feedback.classList.contains('correct') && feedback.textContent.includes('所有题目')) {
        finish(100, { completion: 'all-answers-correct' })
      }
    }
    if (mode === 'backprop') {
      const result = document.getElementById('recognition-result')
      if (result && result.classList.contains('correct')) {
        finish(100, { completion: 'forward-backward-cycle' })
      }
    }
    if (mode === 'lenet' && document.querySelector('.result-digit.active')) {
      finish(90, { completion: 'digit-predicted' })
    }
    if (mode === 'cnn') {
      const description = document.getElementById('step-description')
      if (description && description.textContent.includes('特征处理完成')) {
        finish(100, { completion: 'feature-pipeline-complete' })
      }
    }
  }

  function trackInteraction(event) {
    const target = event.target
    if (!target || (target.closest && target.closest('[aria-label="平台学习任务"]'))) return
    if (mode === 'linear') {
      if (target.id === 'game1-btn') linearMode = 'game1'
      if (target.id === 'game2-btn') linearMode = 'game2'
    }
    interactions += 1
    const targetCount = manualTargets[mode]
    if (targetCount) {
      const percent = Math.min(100, Math.round(interactions * 100 / targetCount))
      if (window.PlatformGame) window.PlatformGame.progress(percent, { interactions })
      if (interactions >= targetCount) markReady('引导操作已完成，可以提交')
    }
    inspectObjective()
  }

  window.addEventListener('DOMContentLoaded', function () {
    createStatus()
    document.addEventListener('click', trackInteraction, true)
    document.addEventListener('change', trackInteraction, true)
    document.addEventListener('input', trackInteraction, true)
    new MutationObserver(inspectObjective).observe(document.body, {
      subtree: true,
      childList: true,
      attributes: true,
      characterData: true
    })
    inspectObjective()
  })
})()

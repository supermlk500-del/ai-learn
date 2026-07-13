(function () {
  const script = document.currentScript
  const mode = script && script.dataset ? script.dataset.mode : 'guided'
  const startedAt = Date.now()
  let interactions = 0
  let objectiveReady = false
  let finished = false
  let actionButton
  let statusText

  const manualTargets = {
    linear: 6,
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
    statusText.textContent = '完成游戏目标后可提交成绩'
    actionButton = document.createElement('button')
    actionButton.type = 'button'
    actionButton.textContent = '完成学习'
    actionButton.disabled = true
    actionButton.style.cssText = 'border:0;padding:7px 12px;background:#2563eb;color:white;font-weight:600;cursor:pointer'
    actionButton.addEventListener('click', function () {
      if (objectiveReady) finish(85, { completion: 'guided-interaction' })
    })
    panel.append(statusText, actionButton)
    document.body.appendChild(panel)
  }

  function inspectObjective() {
    if (finished) return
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

(function () {
  const params = new URLSearchParams(window.location.search)
  const sessionId = params.get('platformSession') || ''
  const nonce = params.get('platformNonce') || ''
  const startedAt = Date.now()
  let completed = false

  function send(type, payload) {
    if (window.parent === window) return
    window.parent.postMessage({
      type,
      sessionId,
      nonce,
      ...payload
    }, '*')
  }

  window.PlatformGame = Object.freeze({
    ready(meta) {
      send('platform-game-ready', { meta: meta || {} })
    },
    progress(percent, detail) {
      send('platform-game-progress', {
        percent: Math.max(0, Math.min(100, Number(percent) || 0)),
        detail: detail || {}
      })
    },
    complete(result) {
      if (completed) return
      completed = true
      const value = result || {}
      send('platform-game-complete', {
        score: Math.max(0, Math.min(100, Number(value.score) || 100)),
        durationSeconds: Math.max(1, Math.round((Date.now() - startedAt) / 1000)),
        evidence: value.evidence || {}
      })
    }
  })

  window.addEventListener('DOMContentLoaded', function () {
    window.PlatformGame.ready({ title: document.title })
  })
})()

export default {
  mounted(el: HTMLElement) {
    el.classList.add('reveal-item')
    // Set initial state
    el.style.opacity = '0'
    el.style.transform = 'translateY(30px)'
    el.style.transition = 'opacity 700ms cubic-bezier(0.22, 1, 0.36, 1), transform 700ms cubic-bezier(0.22, 1, 0.36, 1)'

    if ('IntersectionObserver' in window && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      const observer = new IntersectionObserver((entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            el.style.opacity = '1'
            el.style.transform = 'translateY(0)'
            observer.unobserve(el)
          }
        })
      }, { threshold: 0.14 })
      observer.observe(el)
      ;(el as any)._revealObserver = observer
    } else {
      el.style.opacity = '1'
      el.style.transform = 'translateY(0)'
    }
  },
  unmounted(el: HTMLElement) {
    if ((el as any)._revealObserver) {
      ;(el as any)._revealObserver.disconnect()
    }
  }
}

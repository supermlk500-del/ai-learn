export default {
  mounted(el: HTMLElement, binding: any) {
    const targetValue = Number(binding.value) || 0;
    const duration = 1000;
    const startTime = performance.now();

    const updateCounter = (currentTime: number) => {
      const elapsed = currentTime - startTime;
      const progress = Math.min(elapsed / duration, 1);

      // Easing function: easeOutQuart
      const easeProgress = 1 - Math.pow(1 - progress, 4);
      const currentVal = Math.round(easeProgress * targetValue);

      el.textContent = currentVal.toString();

      if (progress < 1) {
        requestAnimationFrame(updateCounter);
      } else {
        el.textContent = targetValue.toString();
      }
    };

    if ('IntersectionObserver' in window && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      const observer = new IntersectionObserver((entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            requestAnimationFrame(updateCounter);
            observer.unobserve(el);
          }
        });
      }, { threshold: 0.1 });
      observer.observe(el);
      (el as any)._counterObserver = observer;
    } else {
      el.textContent = targetValue.toString();
    }
  },
  updated(el: HTMLElement, binding: any) {
    if (binding.value !== binding.oldValue) {
       el.textContent = binding.value;
    }
  },
  unmounted(el: HTMLElement) {
    if ((el as any)._counterObserver) {
      (el as any)._counterObserver.disconnect();
    }
  }
}

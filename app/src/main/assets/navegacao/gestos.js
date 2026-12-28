// Gestos da pré-visualização em ecrã inteiro. Não interfere com o que a página já usa:
// canvas, campos, zonas com scroll próprio, touch-action:none ou preventDefault().
(function () {
  if (window.__jlGestos) return;
  window.__jlGestos = true;
  var x, y, t, vale, topo, podeEsq, podeDir;

  addEventListener('touchstart', function (e) {
    vale = e.touches.length === 1;
    if (!vale) return;
    x = e.touches[0].clientX;
    y = e.touches[0].clientY;
    t = Date.now();
    topo = true;
    podeEsq = podeDir = false; // há scroll horizontal por fazer nesse sentido?
    for (var el = e.target; el && el.nodeType === 1; el = el.parentElement) {
      var s = getComputedStyle(el);
      if (/^(CANVAS|INPUT|TEXTAREA|SELECT|VIDEO)$/.test(el.tagName) || el.isContentEditable ||
          s.touchAction === 'none') vale = false;
      if (el.scrollTop > 0) topo = false;
      if (el.scrollWidth > el.clientWidth + 1 && /auto|scroll/.test(s.overflowX)) {
        if (el.scrollLeft > 0) podeEsq = true;
        if (el.scrollLeft + el.clientWidth < el.scrollWidth - 1) podeDir = true;
      }
    }
    var d = document.scrollingElement;
    if (d) {
      if (d.scrollTop > 0) topo = false;
      if (d.scrollLeft > 0) podeEsq = true;
      if (d.scrollLeft + d.clientWidth < d.scrollWidth - 1) podeDir = true;
    }
  }, { capture: true, passive: true });

  addEventListener('touchmove', function (e) {
    if (e.defaultPrevented || e.touches.length > 1) vale = false;
  }, { passive: true });

  addEventListener('touchend', function (e) {
    if (!vale || e.defaultPrevented) return;
    vale = false;
    if (window.visualViewport && visualViewport.scale > 1.05) return; // com zoom, arrastar é deslocar
    var dx = e.changedTouches[0].clientX - x;
    var dy = e.changedTouches[0].clientY - y;
    if (Date.now() - t > 800) return;
    if (Math.abs(dx) > innerWidth * 0.3 && Math.abs(dx) > 2 * Math.abs(dy)) {
      if (dx > 0 && !podeEsq) JLNavegacao.voltar();
      else if (dx < 0 && !podeDir) JLNavegacao.avancar();
    } else if (topo && dy > innerHeight * 0.25 && dy > 2 * Math.abs(dx)) {
      JLNavegacao.recarregar();
    }
  }, { passive: true });
})();

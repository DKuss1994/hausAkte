// Lädt die Seite neu, solange ein Dokument im Hintergrund verarbeitet wird (Element mit id="aktualisierung").
(() => {
    const hinweis = document.getElementById('aktualisierung');
    if (!hinweis) return;
    const sekunden = Number(hinweis.dataset.sekunden || 15);
    setTimeout(() => window.location.reload(), sekunden * 1000);
})();

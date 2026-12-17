// Suche im Baum: blendet nicht passende Einträge aus und klappt die Pfade zu Treffern auf.
(() => {
    const feld = document.getElementById('baumfilter');
    const baum = document.getElementById('baum');
    if (!feld || !baum) return;
    feld.addEventListener('input', () => {
        const q = feld.value.trim().toLowerCase();
        baum.querySelectorAll('li').forEach((li) => { li.hidden = false; });
        if (!q) return;
        baum.querySelectorAll('li.blatt').forEach((li) => { li.hidden = !li.textContent.toLowerCase().includes(q); });
        // Knoten bottom-up: sichtbar, wenn Name passt oder ein sichtbares Kind hat
        [...baum.querySelectorAll('li:not(.blatt)')].reverse().forEach((li) => {
            const name = li.querySelector(':scope > details > summary').textContent.toLowerCase();
            const sichtbaresKind = li.querySelector(':scope > details > ul > li:not([hidden])');
            li.hidden = !(name.includes(q) || sichtbaresKind);
            if (!li.hidden) li.querySelector(':scope > details').open = true;
        });
    });
})();

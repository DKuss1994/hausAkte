// Prüfansicht: Pause und Stundensumme beim Tippen neu berechnen.
(() => {
    const formular = document.getElementById('pruefung');
    if (!formular) return;
    const minuten = (text) => {
        const m = (text || '').trim().match(/^(\d{1,2})\s*[:.,]?\s*(\d{2})$/);
        return m ? Number(m[1]) * 60 + Number(m[2]) : null;
    };
    const aktualisieren = () => {
        let summe = 0;
        formular.querySelectorAll('.dienstzeile').forEach((zeile) => {
            const b = minuten(zeile.querySelector('.beginn')?.value);
            const e = minuten(zeile.querySelector('.ende')?.value);
            const s = minuten(zeile.querySelector('.stunden')?.value);
            const pause = zeile.querySelector('.pause');
            if (s !== null) summe += s;
            if (b !== null && e !== null && s !== null) {
                const anwesend = (e > b ? e - b : e + 1440 - b);
                const p = anwesend - s;
                pause.textContent = p + ' Min.';
                pause.classList.toggle('markiert', ![0, 30, 45, 60].includes(p));
            }
        });
        document.getElementById('summe-live').textContent =
            'Summe: ' + Math.floor(summe / 60) + ':' + String(summe % 60).padStart(2, '0') + ' Std.';
    };
    formular.addEventListener('input', aktualisieren);
    aktualisieren();
})();

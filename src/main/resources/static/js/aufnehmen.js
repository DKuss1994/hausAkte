// Kamera-Seite: Fotos sammeln, jedes sofort prüfen lassen, am Ende alle zusammen als ein Dokument speichern.
// Die Fotos bleiben bis zum Speichern nur im Arbeitsspeicher dieser Seite – nichts wird auf dem Handy abgelegt.
(() => {
    const formular = document.getElementById('aufnahme');
    const kamera = document.getElementById('kamera');
    const kameraText = document.getElementById('kamera-text');
    const liste = document.getElementById('seiten');
    const person = document.getElementById('person');
    const speichern = document.getElementById('speichern');
    const fortschritt = document.getElementById('fortschritt');
    const meldung = document.getElementById('meldung');
    const csrfName = document.querySelector('meta[name="_csrf_header"]')?.content;
    const csrfWert = document.querySelector('meta[name="_csrf"]')?.content;

    const seiten = []; // {datei, url, pruefung}
    let ersetzen = null; // Index der Seite, die neu aufgenommen wird

    kamera.multiple = false; // mit JavaScript: ein Foto pro Druck, direkt aus der Kamera
    kamera.removeAttribute('name');
    kamera.classList.add('unsichtbar'); // der grüne Knopf (Label) öffnet die Kamera

    const zeigeMeldung = (text, fehler = false) => {
        meldung.hidden = !text;
        meldung.className = 'meldung' + (fehler ? ' fehler' : '');
        meldung.textContent = text || '';
    };

    const aktualisieren = () => {
        liste.replaceChildren(...seiten.map((s, i) => {
            const li = document.createElement('li');
            li.className = 'seite' + (s.pruefung === null ? ' prueft' : s.pruefung.inOrdnung ? ' gut' : ' warnung');
            const bild = document.createElement('img');
            bild.src = s.url;
            bild.alt = `Seite ${i + 1}`;
            const text = document.createElement('div');
            const titel = document.createElement('strong');
            titel.textContent = `Seite ${i + 1}`;
            const status = document.createElement('small');
            status.textContent = s.pruefung === null ? 'wird geprüft …'
                : s.pruefung.inOrdnung ? '✓ Gut lesbar' : '⚠ ' + s.pruefung.hinweise.join(' ');
            const knoepfe = document.createElement('div');
            knoepfe.className = 'knoepfe';
            const neu = document.createElement('button');
            neu.type = 'button';
            neu.className = 'zweitrangig';
            neu.textContent = 'Neu aufnehmen';
            neu.onclick = () => { ersetzen = i; kamera.click(); };
            const weg = document.createElement('button');
            weg.type = 'button';
            weg.className = 'zweitrangig';
            weg.textContent = 'Entfernen';
            weg.onclick = () => { URL.revokeObjectURL(s.url); seiten.splice(i, 1); aktualisieren(); };
            knoepfe.append(neu, weg);
            text.append(titel, status, knoepfe);
            li.append(bild, text);
            return li;
        }));
        kameraText.textContent = seiten.length ? '📷 Nächste Seite fotografieren' : '📷 Seite fotografieren';
        speichern.disabled = seiten.length === 0;
        speichern.textContent = seiten.length > 1 ? `Speichern (${seiten.length} Seiten)` : 'Speichern';
    };

    // Für die Prüfung reicht eine kleine Fassung (ca. 1000 px) – das spart WLAN und Akku.
    const pruefen = async (seite) => {
        try {
            const bitmap = await createImageBitmap(seite.datei);
            const faktor = Math.min(1, 1000 / Math.max(bitmap.width, bitmap.height));
            const leinwand = document.createElement('canvas');
            leinwand.width = Math.round(bitmap.width * faktor);
            leinwand.height = Math.round(bitmap.height * faktor);
            leinwand.getContext('2d').drawImage(bitmap, 0, 0, leinwand.width, leinwand.height);
            const klein = await new Promise((fertig) => leinwand.toBlob(fertig, 'image/jpeg', 0.9));
            const daten = new FormData();
            daten.append('bild', klein, 'pruefung.jpg');
            daten.append('breite', String(bitmap.width));
            daten.append('hoehe', String(bitmap.height));
            bitmap.close();
            const antwort = await fetch('/api/aufnahme/pruefen', {
                method: 'POST', body: daten, headers: csrfName ? {[csrfName]: csrfWert} : {},
            });
            seite.pruefung = antwort.ok ? await antwort.json() : {inOrdnung: true, hinweise: []};
        } catch (e) {
            seite.pruefung = {inOrdnung: true, hinweise: []}; // z. B. HEIC: nicht prüfbar, trotzdem speicherbar
        }
        aktualisieren();
    };

    kamera.addEventListener('change', () => {
        const datei = kamera.files[0];
        kamera.value = '';
        if (!datei) return;
        zeigeMeldung('');
        const seite = {datei, url: URL.createObjectURL(datei), pruefung: null};
        if (ersetzen !== null && seiten[ersetzen]) {
            URL.revokeObjectURL(seiten[ersetzen].url);
            seiten[ersetzen] = seite;
        } else {
            seiten.push(seite);
        }
        ersetzen = null;
        aktualisieren();
        pruefen(seite);
    });

    const hochladen = (erzwingen = false) => {
        const daten = new FormData();
        seiten.forEach((s, i) => daten.append('seiten', s.datei, s.datei.name || `seite-${i + 1}.jpg`));
        if (person.value) daten.append('person', person.value);
        if (erzwingen) daten.append('erzwingen', 'true');
        const xhr = new XMLHttpRequest();
        xhr.open('POST', '/api/aufnahme');
        if (csrfName) xhr.setRequestHeader(csrfName, csrfWert);
        speichern.disabled = true;
        fortschritt.hidden = false;
        fortschritt.value = 0;
        xhr.upload.onprogress = (e) => { if (e.lengthComputable) fortschritt.value = (e.loaded / e.total) * 100; };
        xhr.onload = () => {
            fortschritt.hidden = true;
            if (xhr.status !== 200) {
                zeigeMeldung(xhr.status === 413 ? 'Die Fotos sind zusammen zu groß.' : 'Fehler beim Speichern – bitte nochmal versuchen.', true);
                speichern.disabled = false;
                return;
            }
            const e = JSON.parse(xhr.responseText);
            if (e.art === 'GESPEICHERT') {
                seiten.forEach((s) => URL.revokeObjectURL(s.url));
                seiten.length = 0;
                aktualisieren();
                zeigeMeldung('✓ ' + e.meldung + ' ');
                const link = document.createElement('a');
                link.href = `/dokumente/${e.dokumentId}`;
                link.textContent = 'Ansehen';
                meldung.append(link);
            } else if (e.art === 'DUBLETTE') {
                zeigeMeldung('Mindestens ein Foto ist schon gespeichert. ', true);
                const vorhanden = document.createElement('a');
                vorhanden.href = `/dokumente/${e.vorhandenesId}`;
                vorhanden.textContent = 'Vorhandenes ansehen';
                const trotzdem = document.createElement('button');
                trotzdem.type = 'button';
                trotzdem.className = 'zweitrangig';
                trotzdem.textContent = 'Trotzdem speichern';
                trotzdem.onclick = () => hochladen(true);
                meldung.append(vorhanden, ' ', trotzdem);
                speichern.disabled = false;
            } else {
                zeigeMeldung(e.meldung, true);
                speichern.disabled = false;
            }
        };
        xhr.onerror = () => {
            fortschritt.hidden = true;
            zeigeMeldung('Keine Verbindung zum Server – die Fotos sind noch da, bitte nochmal speichern.', true);
            speichern.disabled = false;
        };
        xhr.send(daten);
    };

    formular.addEventListener('submit', (e) => {
        e.preventDefault();
        if (!seiten.length) return;
        const warnungen = seiten.filter((s) => s.pruefung && !s.pruefung.inOrdnung).length;
        if (warnungen && !confirm(`${warnungen} Seite(n) sind vielleicht schlecht lesbar. Trotzdem speichern?`)) return;
        hochladen();
    });

    window.addEventListener('beforeunload', (e) => {
        if (seiten.length) { e.preventDefault(); e.returnValue = ''; }
    });

    aktualisieren();
})();

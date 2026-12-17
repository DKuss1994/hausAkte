// Upload mit Fortschritt je Datei. Ohne JavaScript funktioniert das Formular trotzdem (alles auf einmal).
(() => {
    const formular = document.getElementById('upload');
    const auswahl = document.getElementById('dateien');
    const zone = document.getElementById('ablagezone');
    const liste = document.getElementById('ergebnisse');
    const person = document.getElementById('person');
    const csrfName = document.querySelector('meta[name="_csrf_header"]')?.content;
    const csrfWert = document.querySelector('meta[name="_csrf"]')?.content;

    const eintrag = (datei) => {
        const li = document.createElement('li');
        const name = document.createElement('strong');
        name.textContent = datei.name;
        const balken = document.createElement('progress');
        balken.max = 100;
        balken.value = 0;
        const text = document.createElement('small');
        text.textContent = 'wird hochgeladen …';
        li.append(name, balken, text);
        liste.prepend(li);
        return {li, balken, text};
    };

    const zeigeErgebnis = (anzeige, ergebnisse, datei) => {
        anzeige.balken.remove();
        const [erstes, ...weitere] = ergebnisse;
        anzeige.li.className = erstes.art.toLowerCase();
        anzeige.text.textContent = erstes.meldung;
        if (erstes.dokumentId) {
            const link = document.createElement('a');
            link.href = `/dokumente/${erstes.dokumentId}`;
            link.textContent = 'Ansehen';
            anzeige.li.append(link);
        }
        if (erstes.art === 'DUBLETTE') {
            const vorhanden = document.createElement('a');
            vorhanden.href = `/dokumente/${erstes.vorhandenesId}`;
            vorhanden.textContent = 'Vorhandenes ansehen';
            const trotzdem = document.createElement('button');
            trotzdem.type = 'button';
            trotzdem.className = 'zweitrangig';
            trotzdem.textContent = 'Trotzdem speichern';
            trotzdem.onclick = () => { anzeige.li.remove(); hochladen(datei, true); };
            anzeige.li.append(vorhanden, trotzdem);
        }
        // Bei ZIP-Dateien: jede enthaltene Datei als eigene Zeile
        weitere.forEach((e) => {
            const li = document.createElement('li');
            li.className = e.art.toLowerCase();
            li.innerHTML = '<strong></strong><small></small>';
            li.querySelector('strong').textContent = e.dateiname;
            li.querySelector('small').textContent = e.meldung;
            anzeige.li.after(li);
        });
    };

    // Fotos eines Rutschs bilden einen Stapel; die App erkennt darin mehrseitige Dokumente.
    const hochladen = (datei, erzwingen = false, stapel = null, position = 0) => new Promise((fertig) => {
        const anzeige = eintrag(datei);
        const daten = new FormData();
        daten.append('datei', datei);
        if (person.value) daten.append('person', person.value);
        if (erzwingen) daten.append('erzwingen', 'true');
        if (stapel) { daten.append('stapel', stapel); daten.append('position', String(position)); }
        const xhr = new XMLHttpRequest();
        xhr.open('POST', '/api/erfassung');
        if (csrfName) xhr.setRequestHeader(csrfName, csrfWert);
        xhr.upload.onprogress = (e) => { if (e.lengthComputable) anzeige.balken.value = (e.loaded / e.total) * 100; };
        xhr.onload = () => {
            if (xhr.status === 200) {
                zeigeErgebnis(anzeige, JSON.parse(xhr.responseText), datei);
            } else {
                anzeige.balken.remove();
                anzeige.li.className = 'abgelehnt';
                anzeige.text.textContent = xhr.status === 413 ? 'Die Datei ist zu groß.' : 'Fehler beim Hochladen.';
            }
            fertig();
        };
        xhr.onerror = () => {
            anzeige.balken.remove();
            anzeige.li.className = 'abgelehnt';
            anzeige.text.textContent = 'Keine Verbindung zum Server.';
            fertig();
        };
        xhr.send(daten);
    });

    const neueId = () => (crypto.randomUUID ? crypto.randomUUID()
        : '10000000-1000-4000-8000-100000000000'.replace(/[018]/g, (c) => (c ^ crypto.getRandomValues(new Uint8Array(1))[0] & 15 >> c / 4).toString(16)));

    const alleHochladen = async (dateien) => {
        const sortiert = [...dateien].sort((a, b) => a.lastModified - b.lastModified); // Aufnahmereihenfolge
        const stapel = sortiert.length > 1 ? neueId() : null;
        for (const [i, datei] of sortiert.entries()) await hochladen(datei, false, stapel, i); // nacheinander schont Handy und Server
        auswahl.value = '';
    };

    formular.addEventListener('submit', (e) => {
        e.preventDefault();
        alleHochladen([...auswahl.files]);
    });
    auswahl.addEventListener('change', () => alleHochladen([...auswahl.files]));
    ['dragenter', 'dragover'].forEach((t) => zone.addEventListener(t, (e) => { e.preventDefault(); zone.classList.add('aktiv'); }));
    ['dragleave', 'drop'].forEach((t) => zone.addEventListener(t, () => zone.classList.remove('aktiv')));
    zone.addEventListener('drop', (e) => { e.preventDefault(); alleHochladen([...e.dataTransfer.files]); });
})();

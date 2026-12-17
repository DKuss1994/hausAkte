// Lädt Fristen und Dubletten-Hinweise eines Dokuments in die Detailseite.
['zusammenfassung', 'fristen', 'dubletten'].forEach((name) => {
    const ziel = document.getElementById(name);
    if (!ziel) return;
    fetch(ziel.dataset.url, {credentials: 'same-origin'})
        .then((r) => r.ok ? r.text() : '')
        .then((html) => {
            const csrf = document.querySelector('meta[name="_csrf"]')?.content;
            ziel.innerHTML = html;
            if (csrf) ziel.querySelectorAll('form[method="post"]').forEach((f) => {
                if (!f.querySelector('input[name="_csrf"]')) {
                    const i = document.createElement('input');
                    i.type = 'hidden'; i.name = '_csrf'; i.value = csrf; f.append(i);
                }
            });
        });
});

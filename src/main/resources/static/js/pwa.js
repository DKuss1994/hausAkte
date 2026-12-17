// Macht hausAkte installierbar („Zum Startbildschirm hinzufügen“). Der Service Worker speichert nur Design/Skripte.
if ('serviceWorker' in navigator && window.isSecureContext) {
    window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js', {scope: '/'}).catch(() => {}));
}

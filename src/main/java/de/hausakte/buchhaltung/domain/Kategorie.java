package de.hausakte.buchhaltung.domain;

/** Kategorien des EÜR-Journals, angelehnt an die Anlage EÜR (vereinfacht für Kleinunternehmer). */
public enum Kategorie {
    ERLOESE(true, "Betriebseinnahmen (Kleinunternehmer)"),
    SONSTIGE_EINNAHME(true, "Sonstige Betriebseinnahmen"),
    WAREN(false, "Waren, Material"),
    FREMDLEISTUNGEN(false, "Fremdleistungen"),
    ARBEITSMITTEL(false, "Arbeitsmittel / geringwertige Wirtschaftsgüter (bis 800 € netto)"),
    SOFTWARE(false, "Software, Lizenzen, Abos"),
    TELEFON_INTERNET(false, "Telefon, Internet"),
    FAHRTKOSTEN(false, "Fahrtkosten"),
    FORTBILDUNG(false, "Fortbildung, Fachliteratur"),
    BUEROBEDARF(false, "Bürobedarf, Porto"),
    VERSICHERUNGEN(false, "Versicherungen, Beiträge"),
    BANKGEBUEHREN(false, "Kontoführung, Gebühren"),
    WERBUNG(false, "Werbung"),
    SONSTIGE_AUSGABE(false, "Sonstige Betriebsausgaben");

    public final boolean einnahme;
    public final String name;

    Kategorie(boolean einnahme, String name) {
        this.einnahme = einnahme;
        this.name = name;
    }
}

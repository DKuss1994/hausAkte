package de.hausakte.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DateiformatBueroTest {

    static final byte[] ZIP = {'P', 'K', 3, 4, 0, 0};
    static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    @Test
    void excel_und_word_sind_keine_zip_archive() {
        assertThat(Dateiformat.erkenne(ZIP, "Einnahmen.xlsx")).isEqualTo(Dateiformat.XLSX);
        assertThat(Dateiformat.erkenne(ZIP, "Brief.DOCX")).isEqualTo(Dateiformat.DOCX);
        assertThat(Dateiformat.erkenne(ZIP, "Tabelle.ods")).isEqualTo(Dateiformat.ODS);
        assertThat(Dateiformat.erkenne(ZIP, "Fotos.zip")).isEqualTo(Dateiformat.ZIP);
        assertThat(Dateiformat.erkenne(OLE2, "alt.xls")).isEqualTo(Dateiformat.XLS);
        assertThat(Dateiformat.erkenne(OLE2, "alt.doc")).isEqualTo(Dateiformat.DOC);
        assertThat(Dateiformat.erkenne("Datum;Betrag".getBytes(), "liste.csv")).isEqualTo(Dateiformat.CSV);
        assertThat(Dateiformat.erkenne("Datum;Betrag".getBytes(), "notiz.txt")).isEqualTo(Dateiformat.UNBEKANNT);
        assertThat(Dateiformat.XLSX.istBuero()).isTrue();
        assertThat(Dateiformat.PDF.istBuero()).isFalse();
    }
}

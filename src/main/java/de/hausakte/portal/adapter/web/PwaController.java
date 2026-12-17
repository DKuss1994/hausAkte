package de.hausakte.portal.adapter.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;

/** Service Worker für „Zum Startbildschirm hinzufügen“: muss unter / liegen und darf nie veralten. */
@Controller
class PwaController {

    @GetMapping("/sw.js")
    ResponseEntity<byte[]> serviceWorker() throws IOException {
        byte[] inhalt = new ClassPathResource("pwa/sw.js").getContentAsByteArray();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/javascript;charset=UTF-8"))
                .cacheControl(CacheControl.noCache())
                .header("Service-Worker-Allowed", "/")
                .body(inhalt);
    }
}

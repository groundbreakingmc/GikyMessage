package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A link without a scheme opens over https, whether it is written, taken from the text of its
 * segment or read from a placeholder.
 */
class LinkSchemeTest extends TextTestBase {

    @Test
    void aLinkWithoutASchemeOpensOverHttps() {
        assertEquals(ClickEvent.openUrl("https://example.com"), Text.of("[x](url:example.com)").render().clickEvent());
        assertEquals(ClickEvent.openUrl("https://example.com"), Text.of("[&b&nexample.com](url)").render().clickEvent());
        assertEquals(ClickEvent.openUrl("https://example.com/vote"),
                bound("[x](url:{site}/vote)").render((key, out) -> out.text("example.com")).clickEvent());
    }

    @Test
    void aLinkWithASchemeIsKept() {
        assertEquals(ClickEvent.openUrl("http://example.com"), Text.of("[x](url:http://example.com)").render().clickEvent());
        assertEquals(ClickEvent.openUrl("https://example.com"), Text.of("[x](url:https://example.com)").render().clickEvent());
    }
}

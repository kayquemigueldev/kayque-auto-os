package dev.kayquemiguel.autoos.ui;

import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge.ConnectionState;

import org.junit.Test;

import static org.junit.Assert.*;

public class WelcomePolicyTest {
    @Test public void greetingUsesLocalHourBoundaries() {
        assertEquals("Boa noite, Kayque.", WelcomePolicy.greeting(0));
        assertEquals("Boa noite, Kayque.", WelcomePolicy.greeting(4));
        assertEquals("Bom dia, Kayque.", WelcomePolicy.greeting(5));
        assertEquals("Bom dia, Kayque.", WelcomePolicy.greeting(11));
        assertEquals("Boa tarde, Kayque.", WelcomePolicy.greeting(12));
        assertEquals("Boa tarde, Kayque.", WelcomePolicy.greeting(17));
        assertEquals("Boa noite, Kayque.", WelcomePolicy.greeting(18));
        assertEquals("Boa noite, Kayque.", WelcomePolicy.greeting(23));
    }

    @Test public void weatherNeverInventsAReadingAndPreservesCacheSource() {
        assertEquals("Clima sem leitura", WelcomePolicy.weather(null, null));
        assertEquals("Clima sem leitura", WelcomePolicy.weather("—°", "Buscando GPS..."));
        assertEquals("Clima sem leitura", WelcomePolicy.weather("?", "Clima indisponível"));
        assertEquals("26°C · Local atual", WelcomePolicy.weather("26°", "Local atual\nGaroa"));
        assertEquals("23°C · Brusque\ncache 6 min",
                WelcomePolicy.weather("23°", "Brusque\nNublado\ncache 6 min"));
        assertEquals("-3°C · Local atual", WelcomePolicy.weather("-3°", "Local atual\nNeve"));
    }

    @Test public void companionDoesNotConfuseOptInWithAnAuthenticatedConnection() {
        assertEquals("GPS iPhone desativado", WelcomePolicy.companion(ConnectionState.DISABLED));
        assertEquals("Aguardando iPhone", WelcomePolicy.companion(ConnectionState.WAITING));
        assertEquals("iPhone conectado", WelcomePolicy.companion(ConnectionState.CONNECTED));
        assertEquals(4500L, WelcomePolicy.DURATION_MS);
    }
}

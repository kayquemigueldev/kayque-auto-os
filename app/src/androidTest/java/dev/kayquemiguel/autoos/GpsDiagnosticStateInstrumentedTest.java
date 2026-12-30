package dev.kayquemiguel.autoos;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.kayquemiguel.autoos.infrastructure.GpsDiagnosticState;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class GpsDiagnosticStateInstrumentedTest {
    @Test public void missingCallbacksAreNotZeroSatellites() {
        GpsDiagnosticState state = new GpsDiagnosticState();
        assertTrue(state.report(1000).contains("Satélites: aguardando dados"));
        state.started();
        state.satellites(0, 0, Float.NaN, 2000);
        assertTrue(state.report(2000).contains("Satélites: 0"));
        assertTrue(state.report(2000).contains("Usados na posição: 0"));
        assertFalse(state.report(2000).contains("Sinal mais forte"));
    }

    @Test public void reportsSignalAndFixSeparately() {
        GpsDiagnosticState state = new GpsDiagnosticState();
        state.satellites(7, 3, 32.5f, 1000);
        assertTrue(state.report(1000).contains("Satélites: 7"));
        assertTrue(state.report(1000).contains("Usados na posição: 3"));
        assertTrue(state.report(1000).contains("32,5 dB-Hz"));
        assertTrue(state.report(1000).contains("aguardando fix"));
        state.firstFix(3000);
        state.fix(5.5f, false, 4000);
        assertTrue(state.report(4000).contains("Posição GPS: recebida"));
        assertTrue(state.report(4000).contains("5,5 m"));
        assertTrue(state.report(4000).contains("Primeiro fix: 3.0 s"));
    }

    @Test public void oldReportsAndMockFixAreMarked() {
        GpsDiagnosticState state = new GpsDiagnosticState();
        state.satellites(5, 2, 20, 1000);
        state.fix(8, true, 1000);
        assertTrue(state.report(1500).contains("Posição GPS: simulada"));
        assertFalse(state.report(15999).contains("dados antigos"));
        assertTrue(state.report(16000).contains("Usados na posição: 2 (dados antigos)"));
        assertTrue(state.report(16000).contains("Posição GPS: simulada (dados antigos)"));
    }

    @Test public void ignoresInvalidCountsAndOutOfOrderObservations() {
        GpsDiagnosticState state = new GpsDiagnosticState();
        state.satellites(8, 3, 30, 1000);
        state.satellites(2, 3, 20, 2000);
        state.satellites(1, 0, 10, 500);
        state.fix(Float.NaN, false, 1000);
        state.fix(5, true, 500);
        state.stopped();
        String report = state.report(2000);
        assertTrue(report.contains("Receptor: Receptor parado"));
        assertTrue(report.contains("Satélites: 8"));
        assertTrue(report.contains("Posição GPS: recebida"));
        assertFalse(report.contains("Precisão estimada"));
    }
}

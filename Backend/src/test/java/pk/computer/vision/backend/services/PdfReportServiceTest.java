package pk.computer.vision.backend.services;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pk.computer.vision.backend.dto.PdfReportRequest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PdfReportServiceTest {

    @InjectMocks
    private PdfReportService pdfReportService;

    @Mock
    private HttpServletResponse response;

    private MockServletOutputStream mockOutputStream;

    @BeforeEach
    void setUp() throws IOException {
        mockOutputStream = new MockServletOutputStream();
        when(response.getOutputStream()).thenReturn(mockOutputStream);
    }

    @Test
    void shouldGeneratePdfSuccessfullyWithoutCharts() throws IOException {
        PdfReportRequest request = new PdfReportRequest();

        assertDoesNotThrow(() -> pdfReportService.exportToPdf(request, response),
                "Serwis powinien wygenerować PDF bez błędów, ignorując puste wykresy.");

        verify(response, times(1)).getOutputStream();

        assertTrue(mockOutputStream.getBytes().length > 0, "Wygenerowany plik PDF nie powinien być pusty.");
    }

    @Test
    void shouldGeneratePdfSuccessfullyWithCharts() throws IOException {
        PdfReportRequest request = new PdfReportRequest();

        String dummyBase64Image = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

        request.setTrendsChart(dummyBase64Image);
        request.setMonthlyChart(dummyBase64Image);
        request.setYearlyChart(dummyBase64Image);
        request.setStatusChart(dummyBase64Image);
        request.setTypeChart(dummyBase64Image);

        assertDoesNotThrow(() -> pdfReportService.exportToPdf(request, response),
                "Serwis powinien zdekodować Base64 i wkleić obrazy do PDF bez rzucania wyjątków.");

        verify(response, times(1)).getOutputStream();
        assertTrue(mockOutputStream.getBytes().length > 1000,
                "Wygenerowany PDF z wykresami powinien zawierać więcej danych bajtowych.");
    }

    /**
     * Wewnętrzna klasa pomocnicza symulująca strumień wyjściowy serwera Tomcat (ServletOutputStream).
     * Pozwala przechwycić wygenerowany plik PDF do pamięci RAM (ByteArrayOutputStream),
     * zamiast wysyłać go przez sieć.
     */
    private static class MockServletOutputStream extends ServletOutputStream {
        private final ByteArrayOutputStream baos = new ByteArrayOutputStream();

        @Override
        public void write(int b) {
            baos.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) {
            baos.write(b, off, len);
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener writeListener) {
        }

        public byte[] getBytes() {
            return baos.toByteArray();
        }
    }
}
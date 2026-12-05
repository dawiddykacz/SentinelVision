package pk.computer.vision.backend.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class PdfReportService {

    public void exportToPdf(HttpServletResponse response) throws IOException {
        Document document = new Document(PageSize.A4);
        PdfWriter.getInstance(document, response.getOutputStream());
        document.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, "Cp1250", true, 18);
        Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, "Cp1250", true, 12);
        Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, "Cp1250", true, 11);

        Paragraph title = new Paragraph("Raport Monitoringu SentinelVision", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        document.add(title);

        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        Paragraph subtitle = new Paragraph("Wygenerowano: " + date, normalFont);
        subtitle.setAlignment(Element.ALIGN_CENTER);
        subtitle.setSpacingAfter(20);
        document.add(subtitle);

        long countNew = 0;
        long countAcc = 2;
        long countRej = 0;

        PdfPTable statsTable = new PdfPTable(3);
        statsTable.setWidthPercentage(100);
        statsTable.setSpacingAfter(30);

        statsTable.addCell(createStatsCell("NOWE", String.valueOf(countNew), headerFont, normalFont));
        statsTable.addCell(createStatsCell("POTWIERDZONE", String.valueOf(countAcc), headerFont, normalFont));
        statsTable.addCell(createStatsCell("ODRZUCONE", String.valueOf(countRej), headerFont, normalFont));
        document.add(statsTable);

        Paragraph historyTitle = new Paragraph("Ostatnie potwierdzone incydenty", headerFont);
        historyTitle.setSpacingAfter(10);
        document.add(historyTitle);

        PdfPTable historyTable = new PdfPTable(3);
        historyTable.setWidthPercentage(100);
        historyTable.setWidths(new float[]{2f, 2f, 1.5f});

        historyTable.addCell(new PdfPCell(new Phrase("Data i Czas", headerFont)));
        historyTable.addCell(new PdfPCell(new Phrase("Typ Zdarzenia", headerFont)));
        historyTable.addCell(new PdfPCell(new Phrase("Kamera", headerFont)));

        historyTable.addCell(new PdfPCell(new Phrase("2026-12-05 09:42:28", normalFont)));
        historyTable.addCell(new PdfPCell(new Phrase("DANGEROUS_ITEM", normalFont)));
        historyTable.addCell(new PdfPCell(new Phrase("05477118", normalFont)));

        historyTable.addCell(new PdfPCell(new Phrase("2026-12-05 09:24:13", normalFont)));
        historyTable.addCell(new PdfPCell(new Phrase("DANGEROUS_ITEM", normalFont)));
        historyTable.addCell(new PdfPCell(new Phrase("9952b596", normalFont)));

        document.add(historyTable);
        document.close();
    }

    private PdfPCell createStatsCell(String label, String value, Font headerFont, Font valueFont) {
        PdfPCell cell = new PdfPCell();
        cell.setPadding(10);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);

        Paragraph pValue = new Paragraph(value, headerFont);
        pValue.setAlignment(Element.ALIGN_CENTER);

        Paragraph pLabel = new Paragraph(label, valueFont);
        pLabel.setAlignment(Element.ALIGN_CENTER);

        cell.addElement(pValue);
        cell.addElement(pLabel);
        return cell;
    }
}
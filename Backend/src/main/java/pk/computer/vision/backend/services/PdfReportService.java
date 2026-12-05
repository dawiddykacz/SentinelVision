package pk.computer.vision.backend.services;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpServletResponse;
import pk.computer.vision.backend.dto.PdfReportRequest;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

@Service
public class PdfReportService {

    public void exportToPdf(PdfReportRequest request, HttpServletResponse response) throws Exception {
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

        PdfPTable statsTable = new PdfPTable(3);
        statsTable.setWidthPercentage(100);
        statsTable.setSpacingAfter(20);

        statsTable.addCell(createStatsCell("NOWE", "0", headerFont, normalFont));
        statsTable.addCell(createStatsCell("POTWIERDZONE", "2", headerFont, normalFont));
        statsTable.addCell(createStatsCell("ODRZUCONE", "0", headerFont, normalFont));
        document.add(statsTable);

        addChartImage(document, request.getTrendsChart(), "Aktywnosc (Ostatnie 7 dni)", headerFont, true);
        addChartImage(document, request.getMonthlyChart(), "Aktywnosc (Ostatnie 12 m-cy)", headerFont, true);

        document.newPage();

        addChartImage(document, request.getYearlyChart(), "Aktywnosc (Ostatnie 5 lat)", headerFont, true);

        addChartImage(document, request.getStatusChart(), "Rozklad statusow", headerFont, false);

        addChartImage(document, request.getTypeChart(), "Najczestsze typy zagrozien", headerFont, true);

        document.newPage();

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

        document.add(historyTable);
        document.close();
    }

    private void addChartImage(Document document, String base64Data, String titleText, Font font, boolean fullWidth) throws Exception {
        if (base64Data != null && base64Data.contains(",")) {
            Paragraph title = new Paragraph(titleText, font);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(5);
            document.add(title);

            String base64Image = base64Data.substring(base64Data.indexOf(",") + 1);
            byte[] imageBytes = java.util.Base64.getDecoder().decode(base64Image);

            Image img = Image.getInstance(imageBytes);
            img.setAlignment(Element.ALIGN_CENTER);

            if (fullWidth) {
                float documentWidth = document.getPageSize().getWidth() - document.leftMargin() - document.rightMargin();
                float scale = (documentWidth / img.getWidth()) * 100;
                img.scalePercent(scale);
            } else {
                img.scaleToFit(250, 250);
            }

            img.setSpacingAfter(20f);
            document.add(img);
        }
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

    private void addChartImage(Document document, String base64Data, String titleText, Font font) throws Exception {
        if (base64Data != null && base64Data.contains(",")) {
            Paragraph title = new Paragraph(titleText, font);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(5);
            document.add(title);

            String base64Image = base64Data.substring(base64Data.indexOf(",") + 1);
            byte[] imageBytes = Base64.getDecoder().decode(base64Image);

            Image img = Image.getInstance(imageBytes);
            img.setAlignment(Element.ALIGN_CENTER);
            img.scaleToFit(500, 250);

            img.setSpacingAfter(15f);

            document.add(img);
        }
    }
}
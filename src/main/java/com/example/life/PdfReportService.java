package com.example.life;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PdfReportService {

    @Autowired
    private DocumentRepository documentRepository;

    public String generateBillPdf(Long userId) throws Exception {
        List<com.example.life.Document> docs = documentRepository.findByUserIdAndCategory(userId, "BILL");
        if (docs.isEmpty()) {
            docs = documentRepository.findByUserId(userId);
            docs.removeIf(d -> !"BILL".equalsIgnoreCase(d.getCategory()));
        }

        String directoryPath = System.getProperty("java.io.tmpdir");
        if (!directoryPath.endsWith(File.separator)) {
            directoryPath += File.separator;
        }

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String filename = "bills_report_" + userId + "_" + timestamp + ".pdf";
        Path filePath = Paths.get(directoryPath + filename);

        Document pdfDoc = new Document();
        try {
            PdfWriter.getInstance(pdfDoc, new FileOutputStream(filePath.toFile()));
            pdfDoc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Paragraph title = new Paragraph("Vault Bills Report", titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            pdfDoc.add(title);

            PdfPTable table = new PdfPTable(4);
            table.setWidthPercentage(100);
            table.setSpacingBefore(10f);
            table.setSpacingAfter(10f);

            Font tableHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            PdfPCell cell = new PdfPCell();
            cell.setPadding(5);
            
            cell.setPhrase(new Phrase("Bill Name", tableHeaderFont));
            table.addCell(cell);
            cell.setPhrase(new Phrase("Amount", tableHeaderFont));
            table.addCell(cell);
            cell.setPhrase(new Phrase("Due Date", tableHeaderFont));
            table.addCell(cell);
            cell.setPhrase(new Phrase("Status", tableHeaderFont));
            table.addCell(cell);

            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 12);
            for (com.example.life.Document doc : docs) {
                table.addCell(new Phrase(doc.getFileName() != null ? doc.getFileName() : "N/A", cellFont));
                table.addCell(new Phrase(doc.getAmount() != null ? String.format("%.2f", doc.getAmount()) : "0.00", cellFont));
                table.addCell(new Phrase(doc.getDueDate() != null ? doc.getDueDate().toString() : "N/A", cellFont));
                table.addCell(new Phrase(doc.getStatus() != null ? doc.getStatus() : "N/A", cellFont));
            }

            pdfDoc.add(table);
        } catch (DocumentException e) {
            e.printStackTrace();
            throw new Exception("Error generating PDF: " + e.getMessage());
        } finally {
            if (pdfDoc.isOpen()) {
                pdfDoc.close();
            }
        }

        return filename;
    }
}


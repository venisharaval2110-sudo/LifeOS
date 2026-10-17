package com.example.life;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Service
public class LegalDocumentParserService {

    private static final long MAX_FILE_SIZE_BYTES = 25 * 1024 * 1024; // 25 MB

    public static class ExtractedDocument {
        private String fileName;
        private String fileExtension;
        private long fileSizeBytes;
        private int pageCount = 1;
        private String fullText = "";
        private boolean isTruncated = false;
        private String extractionWarning = null;
        private List<DocumentSection> sections = new ArrayList<>();

        public String getFileName() { return fileName; }
        public void setFileName(String fileName) { this.fileName = fileName; }
        public String getFileExtension() { return fileExtension; }
        public void setFileExtension(String fileExtension) { this.fileExtension = fileExtension; }
        public long getFileSizeBytes() { return fileSizeBytes; }
        public void setFileSizeBytes(long fileSizeBytes) { this.fileSizeBytes = fileSizeBytes; }
        public int getPageCount() { return pageCount; }
        public void setPageCount(int pageCount) { this.pageCount = pageCount; }
        public String getFullText() { return fullText; }
        public void setFullText(String fullText) { this.fullText = fullText; }
        public boolean isTruncated() { return isTruncated; }
        public void setTruncated(boolean truncated) { isTruncated = truncated; }
        public String getExtractionWarning() { return extractionWarning; }
        public void setExtractionWarning(String extractionWarning) { this.extractionWarning = extractionWarning; }
        public List<DocumentSection> getSections() { return sections; }
        public void setSections(List<DocumentSection> sections) { this.sections = sections; }
    }

    public static class DocumentSection {
        private String identifier;
        private String heading;
        private String text;
        private int pageNumber;

        public DocumentSection(String identifier, String heading, String text, int pageNumber) {
            this.identifier = identifier;
            this.heading = heading;
            this.text = text;
            this.pageNumber = pageNumber;
        }

        public String getIdentifier() { return identifier; }
        public String getHeading() { return heading; }
        public String getText() { return text; }
        public int getPageNumber() { return pageNumber; }
    }

    public ExtractedDocument parseDocument(MultipartFile file) {
        ExtractedDocument doc = new ExtractedDocument();
        if (file == null || file.isEmpty()) {
            doc.setFileName("No File Provided");
            doc.setExtractionWarning("The uploaded file was empty or missing.");
            return doc;
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        doc.setFileName(originalName);
        doc.setFileSizeBytes(file.getSize());

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            doc.setExtractionWarning("File size exceeds 25 MB limit. Please upload a smaller legal document.");
            return doc;
        }

        String extension = "";
        int dotIndex = originalName.lastIndexOf('.');
        if (dotIndex >= 0) {
            extension = originalName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
        }
        doc.setFileExtension(extension);

        try {
            switch (extension) {
                case "pdf":
                    parsePdf(file, doc);
                    break;
                case "docx":
                    parseDocx(file, doc);
                    break;
                case "txt":
                case "md":
                case "rtf":
                case "csv":
                case "json":
                default:
                    parsePlainText(file, doc);
                    break;
            }
        } catch (Exception e) {
            doc.setExtractionWarning("Failed to extract document contents: " + e.getMessage());
        }

        // Clean & segment
        if (doc.getFullText() != null && !doc.getFullText().trim().isEmpty()) {
            doc.setFullText(cleanRawText(doc.getFullText()));
            doc.setSections(segmentClauses(doc.getFullText()));
            if (doc.getFullText().length() < 80) {
                doc.setExtractionWarning("Extracted text is very short (" + doc.getFullText().length() + " chars). If this is a scanned PDF or image, an OCR readable text layer is required.");
            }
        } else if (doc.getExtractionWarning() == null) {
            doc.setExtractionWarning("No readable text could be extracted from this document.");
        }

        return doc;
    }

    public ExtractedDocument parsePath(java.nio.file.Path path, String originalName) {
        ExtractedDocument doc = new ExtractedDocument();
        if (path == null || !java.nio.file.Files.exists(path)) {
            doc.setFileName(originalName != null ? originalName : "File Not Found");
            doc.setExtractionWarning("The file on disk could not be found.");
            return doc;
        }
        try {
            long size = java.nio.file.Files.size(path);
            try (InputStream is = java.nio.file.Files.newInputStream(path)) {
                return parseInputStream(is, originalName != null ? originalName : path.getFileName().toString(), size);
            }
        } catch (Exception e) {
            doc.setFileName(originalName != null ? originalName : path.getFileName().toString());
            doc.setExtractionWarning("Failed to read file from disk: " + e.getMessage());
            return doc;
        }
    }

    public ExtractedDocument createFromText(String text, String fileName, int pageCount) {
        ExtractedDocument doc = new ExtractedDocument();
        doc.setFileName(fileName != null ? fileName : "document.txt");
        doc.setFullText(cleanRawText(text != null ? text : ""));
        doc.setPageCount(Math.max(1, pageCount));
        doc.setSections(segmentClauses(doc.getFullText()));
        return doc;
    }

    public ExtractedDocument parseInputStream(InputStream is, String originalName, long fileSize) {
        ExtractedDocument doc = new ExtractedDocument();
        if (is == null) {
            doc.setFileName(originalName != null ? originalName : "No Stream Provided");
            doc.setExtractionWarning("The input stream was null.");
            return doc;
        }
        doc.setFileName(originalName != null ? originalName : "document");
        doc.setFileSizeBytes(fileSize);

        String extension = "";
        int dotIndex = doc.getFileName().lastIndexOf('.');
        if (dotIndex >= 0) {
            extension = doc.getFileName().substring(dotIndex + 1).toLowerCase(Locale.ROOT);
        }
        doc.setFileExtension(extension);

        try {
            byte[] bytes = is.readAllBytes();
            switch (extension) {
                case "pdf":
                    try (PDDocument pdDoc = PDDocument.load(bytes)) {
                        int totalPages = pdDoc.getNumberOfPages();
                        doc.setPageCount(totalPages);
                        PDFTextStripper stripper = new PDFTextStripper();
                        stripper.setSortByPosition(true);
                        StringBuilder fullTextBuilder = new StringBuilder();
                        for (int p = 1; p <= totalPages; p++) {
                            stripper.setStartPage(p);
                            stripper.setEndPage(p);
                            String pageText = stripper.getText(pdDoc);
                            if (pageText != null && !pageText.trim().isEmpty()) {
                                fullTextBuilder.append("[--- Page ").append(p).append(" ---]\n")
                                               .append(pageText.trim()).append("\n\n");
                            }
                        }
                        String extracted = fullTextBuilder.toString().trim();
                        if (extracted.isEmpty()) {
                            doc.setExtractionWarning("PDF contains no extractable digital text. It may be a scanned document or image-only PDF.");
                        } else {
                            doc.setFullText(extracted);
                        }
                    }
                    break;
                case "docx":
                    try (java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(bytes);
                         ZipInputStream zis = new ZipInputStream(bais)) {
                        StringBuilder sb = new StringBuilder();
                        ZipEntry entry;
                        boolean documentXmlFound = false;
                        while ((entry = zis.getNextEntry()) != null) {
                            if ("word/document.xml".equalsIgnoreCase(entry.getName())) {
                                documentXmlFound = true;
                                DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
                                dbFactory.setNamespaceAware(true);
                                dbFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                                dbFactory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                                dbFactory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
                                DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
                                org.w3c.dom.Document xmlDoc = dBuilder.parse(new org.xml.sax.InputSource(zis));
                                xmlDoc.getDocumentElement().normalize();
                                NodeList pList = xmlDoc.getElementsByTagNameNS("*", "p");
                                for (int i = 0; i < pList.getLength(); i++) {
                                    Node pNode = pList.item(i);
                                    String paraText = extractTextContent(pNode).trim();
                                    if (!paraText.isEmpty()) {
                                        sb.append(paraText).append("\n");
                                    }
                                }
                                break;
                            }
                        }
                        if (!documentXmlFound) {
                            doc.setExtractionWarning("Could not find word/document.xml inside DOCX container.");
                        } else {
                            doc.setFullText(sb.toString().trim());
                            doc.setPageCount(Math.max(1, (int) Math.ceil(sb.length() / 2500.0)));
                        }
                    }
                    break;
                case "txt":
                case "md":
                case "rtf":
                case "csv":
                case "json":
                default:
                    String text;
                    try {
                        text = new String(bytes, StandardCharsets.UTF_8);
                    } catch (Exception e) {
                        text = new String(bytes, StandardCharsets.ISO_8859_1);
                    }
                    doc.setFullText(text);
                    doc.setPageCount(Math.max(1, (int) Math.ceil(text.length() / 2500.0)));
                    break;
            }
        } catch (Exception e) {
            doc.setExtractionWarning("Failed to extract document contents: " + e.getMessage());
        }

        if (doc.getFullText() != null && !doc.getFullText().trim().isEmpty()) {
            doc.setFullText(cleanRawText(doc.getFullText()));
            doc.setSections(segmentClauses(doc.getFullText()));
            if (doc.getFullText().length() < 80) {
                doc.setExtractionWarning("Extracted text is very short (" + doc.getFullText().length() + " chars). If this is a scanned PDF or image, an OCR readable text layer is required.");
            }
        } else if (doc.getExtractionWarning() == null) {
            doc.setExtractionWarning("No readable text could be extracted from this document.");
        }
        return doc;
    }

    private void parsePdf(MultipartFile file, ExtractedDocument doc) throws Exception {
        try (InputStream is = file.getInputStream();
             PDDocument pdDoc = PDDocument.load(is)) {
            
            int totalPages = pdDoc.getNumberOfPages();
            doc.setPageCount(totalPages);

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);

            StringBuilder fullTextBuilder = new StringBuilder();
            // Process page by page to track page bounds
            for (int p = 1; p <= totalPages; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String pageText = stripper.getText(pdDoc);
                if (pageText != null && !pageText.trim().isEmpty()) {
                    fullTextBuilder.append("[--- Page ").append(p).append(" ---]\n")
                                   .append(pageText.trim()).append("\n\n");
                }
            }

            String extracted = fullTextBuilder.toString().trim();
            if (extracted.isEmpty()) {
                doc.setExtractionWarning("PDF contains no extractable digital text. It may be a scanned document or image-only PDF.");
            } else {
                doc.setFullText(extracted);
            }
        }
    }

    private void parseDocx(MultipartFile file, ExtractedDocument doc) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = file.getInputStream();
             ZipInputStream zis = new ZipInputStream(is)) {

            ZipEntry entry;
            boolean documentXmlFound = false;

            while ((entry = zis.getNextEntry()) != null) {
                if ("word/document.xml".equalsIgnoreCase(entry.getName())) {
                    documentXmlFound = true;
                    DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
                    dbFactory.setNamespaceAware(true);
                    dbFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                    dbFactory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                    dbFactory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

                    DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
                    // Read without closing stream
                    org.w3c.dom.Document xmlDoc = dBuilder.parse(new org.xml.sax.InputSource(zis));
                    xmlDoc.getDocumentElement().normalize();

                    NodeList pList = xmlDoc.getElementsByTagNameNS("*", "p");
                    for (int i = 0; i < pList.getLength(); i++) {
                        Node pNode = pList.item(i);
                        String paraText = extractTextContent(pNode).trim();
                        if (!paraText.isEmpty()) {
                            sb.append(paraText).append("\n");
                        }
                    }
                    break;
                }
            }

            if (!documentXmlFound) {
                doc.setExtractionWarning("Could not find word/document.xml inside DOCX container.");
            } else {
                doc.setFullText(sb.toString().trim());
                doc.setPageCount(Math.max(1, (int) Math.ceil(sb.length() / 2500.0)));
            }
        }
    }

    private String extractTextContent(Node node) {
        StringBuilder sb = new StringBuilder();
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if ("t".equals(child.getLocalName())) {
                sb.append(child.getTextContent());
            } else if ("tab".equals(child.getLocalName())) {
                sb.append("\t");
            } else if ("br".equals(child.getLocalName()) || "cr".equals(child.getLocalName())) {
                sb.append("\n");
            } else if (child.hasChildNodes()) {
                sb.append(extractTextContent(child));
            }
        }
        return sb.toString();
    }

    private void parsePlainText(MultipartFile file, ExtractedDocument doc) throws Exception {
        byte[] bytes = file.getBytes();
        String text;
        try {
            text = new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            text = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        doc.setFullText(text);
        doc.setPageCount(Math.max(1, (int) Math.ceil(text.length() / 2500.0)));
    }

    private String cleanRawText(String raw) {
        return raw.replace("\r\n", "\n")
                  .replace("\r", "\n")
                  .replaceAll("\u0000", "")
                  .replaceAll("[\\t ]+", " ")
                  .replaceAll("\n{3,}", "\n\n")
                  .trim();
    }

    public List<DocumentSection> segmentClauses(String text) {
        List<DocumentSection> sections = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return sections;

        // Pattern matching:
        // "Clause 1.2 ...", "Section 3 ...", "Article IV ...", "1. Title", "2.1 Title"
        Pattern headingPattern = Pattern.compile(
            "(?m)^(?:\\[--- Page (\\d+) ---\\]\\s*)?(?:(Clause|Section|Article|ARTICLE|SECTION|CLAUSE|§)\\s*(\\d+(?:\\.\\d+)*)|(\\d{1,2}\\.\\d{1,2}(?:\\.\\d{1,2})?)|(\\d{1,2}\\.))\\s*([A-Za-z0-9 ,/\\-()]{2,60})?[:.]?"
        );

        Matcher matcher = headingPattern.matcher(text);
        int lastStart = 0;
        String lastId = "Preamble / Recitals";
        String lastHeading = "Opening Terms";
        int currentPage = 1;

        while (matcher.find()) {
            int matchStart = matcher.start();
            if (matchStart > lastStart) {
                String sectionContent = text.substring(lastStart, matchStart).trim();
                if (!sectionContent.isEmpty()) {
                    sections.add(new DocumentSection(lastId, lastHeading, sectionContent, currentPage));
                }
            }

            if (matcher.group(1) != null) {
                try { currentPage = Integer.parseInt(matcher.group(1)); } catch (Exception ignored) {}
            }

            String prefix = matcher.group(2);
            String num = matcher.group(3);
            String dottedNum = matcher.group(4);
            String singleNum = matcher.group(5);
            String title = matcher.group(6);

            if (prefix != null && num != null) {
                lastId = prefix + " " + num;
            } else if (dottedNum != null) {
                lastId = "Clause " + dottedNum;
            } else if (singleNum != null) {
                lastId = "Section " + singleNum.replace(".", "");
            } else {
                lastId = "Section " + (sections.size() + 1);
            }

            lastHeading = (title != null && !title.trim().isEmpty()) ? title.trim() : lastId;
            lastStart = matcher.end();
        }

        if (lastStart < text.length()) {
            String trailing = text.substring(lastStart).trim();
            if (!trailing.isEmpty()) {
                sections.add(new DocumentSection(lastId, lastHeading, trailing, currentPage));
            }
        }

        // If no structured clauses were identified by regex, segment by double newlines or pages
        if (sections.size() <= 1 && text.length() > 500) {
            String[] paras = text.split("\n\n+");
            sections.clear();
            for (int i = 0; i < paras.length; i++) {
                String p = paras[i].trim();
                if (p.length() > 20) {
                    sections.add(new DocumentSection("Section " + (i + 1), "Paragraph " + (i + 1), p, 1));
                }
            }
        }

        return sections;
    }
}

package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.UUID;
import java.util.Optional;

@Service
public class DocumentService {

    @Autowired private DocumentRepository docRepo;
    @Autowired private SecurityLogRepository logRepo;

    private final Path rootLocation = Paths.get("src/main/resources/static/uploads/vault");

    public DocumentService() {
        try { Files.createDirectories(rootLocation); } catch (Exception e) { e.printStackTrace(); }
    }

    // --- HELPER: Fixes the Constructor Error ---
    private void saveLog(String event, String type, User user) {
        try {
            SecurityLog log = new SecurityLog();
            log.setEvent(event);
            log.setLogType(type);
            log.setUser(user);
            log.setTimestamp(LocalDateTime.now());
            logRepo.save(log);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- 1. SECURE UPLOAD ---
    public void store(MultipartFile file, String category, Double amount, String dueDate, User user) {
        try {
            if (file == null || file.isEmpty()) return;
            
            // Clean file name and prevent path traversal
            String originalName = file.getOriginalFilename();
            if (originalName == null || originalName.isBlank()) {
                originalName = "upload.dat";
            }
            originalName = Paths.get(originalName).getFileName().toString().replaceAll("[/\\\\]", "");

            // Restrict dangerous executable file extensions
            String lower = originalName.toLowerCase();
            if (lower.endsWith(".exe") || lower.endsWith(".bat") || lower.endsWith(".cmd") ||
                lower.endsWith(".sh") || lower.endsWith(".php") || lower.endsWith(".jsp") ||
                lower.endsWith(".jar") || lower.endsWith(".vbs") || lower.endsWith(".ps1") ||
                lower.endsWith(".cgi")) {
                saveLog("Blocked unsafe executable upload: " + originalName, "WARN", user);
                return;
            }
            
            // Generate Secure Name
            String uniqueName = UUID.randomUUID().toString().substring(0, 8) + "_" + originalName;
            Path targetFile = rootLocation.resolve(uniqueName).normalize();
            Path normalizedRoot = rootLocation.toAbsolutePath().normalize();
            if (!targetFile.toAbsolutePath().normalize().startsWith(normalizedRoot)) {
                saveLog("Blocked directory traversal attempt during upload", "WARN", user);
                return;
            }
            
            // Create Database Entry
            Document d = new Document();
            d.setFileName(uniqueName);
            d.setFileSize(file.getSize());
            d.setUploadTime(LocalDateTime.now());
            d.setFileType(file.getContentType());
            d.setCategory(category);
            d.setUser(user);

            if ("BILL".equals(category)) {
                d.setAmount(amount != null ? amount : 0.0);
                d.setDueDate(dueDate != null && !dueDate.isEmpty() ? LocalDate.parse(dueDate) : null);
                d.setStatus("UNPAID");
            }

            // Save File to Disk
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
            
            docRepo.save(d);
            saveLog("Upload: " + uniqueName, "INFO", user);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- 2. SECURE DELETE ---
    public void delete(Long id, User user) {
        if (id == null || user == null) return;
        Optional<Document> docOpt = docRepo.findById(id);
        if (docOpt.isPresent()) {
            Document doc = docOpt.get();
            // Strict Ownership Check & Null-Safety
            if (doc.getUser() != null && doc.getUser().getId().equals(user.getId())) {
                try {
                    if (doc.getFileName() != null) {
                        Path targetPath = rootLocation.resolve(doc.getFileName()).normalize();
                        Path normalizedRoot = rootLocation.toAbsolutePath().normalize();
                        if (targetPath.toAbsolutePath().normalize().startsWith(normalizedRoot)) {
                            Files.deleteIfExists(targetPath);
                        }
                    }
                    docRepo.delete(doc);
                    saveLog("Deleted: " + doc.getFileName(), "WARN", user);
                } catch (Exception e) { e.printStackTrace(); }
            }
        }
    }

    // --- 3. SECURE RENAME ---
    public void rename(Long id, String newName, User user) {
        if (id == null || newName == null || user == null) return;
        Optional<Document> docOpt = docRepo.findById(id);
        if (docOpt.isPresent()) {
            Document doc = docOpt.get();
            if (doc.getUser() != null && doc.getUser().getId().equals(user.getId())) {
                try {
                    String oldName = doc.getFileName();
                    // Sanitize newName to strip directory traversal sequences
                    String cleanNewName = Paths.get(newName).getFileName().toString().replaceAll("[/\\\\]", "");
                    if (cleanNewName.isBlank()) return;

                    // Reject executable extension renames
                    String lowerNew = cleanNewName.toLowerCase();
                    if (lowerNew.endsWith(".exe") || lowerNew.endsWith(".bat") || lowerNew.endsWith(".cmd") ||
                        lowerNew.endsWith(".sh") || lowerNew.endsWith(".php") || lowerNew.endsWith(".jsp") ||
                        lowerNew.endsWith(".jar") || lowerNew.endsWith(".vbs") || lowerNew.endsWith(".ps1")) {
                        saveLog("Blocked unsafe rename to executable: " + cleanNewName, "WARN", user);
                        return;
                    }

                    if (!cleanNewName.contains(".")) {
                        String ext = (oldName != null && oldName.contains(".")) ? oldName.substring(oldName.lastIndexOf(".")) : "";
                        cleanNewName += ext;
                    }
                    Path oldPath = rootLocation.resolve(oldName).normalize();
                    Path newPath = rootLocation.resolve(cleanNewName).normalize();
                    Path normalizedRoot = rootLocation.toAbsolutePath().normalize();
                    
                    if (oldPath.toAbsolutePath().normalize().startsWith(normalizedRoot) &&
                        newPath.toAbsolutePath().normalize().startsWith(normalizedRoot)) {
                        if (Files.exists(oldPath)) {
                            Files.move(oldPath, newPath, StandardCopyOption.REPLACE_EXISTING);
                            doc.setFileName(cleanNewName);
                            docRepo.save(doc);
                            saveLog("Renamed: " + oldName + " to " + cleanNewName, "INFO", user);
                        }
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        }
    }
}
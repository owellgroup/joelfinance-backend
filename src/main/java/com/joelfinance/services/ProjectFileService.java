package com.joelfinance.services;

import com.joelfinance.config.AppProperties;
import com.joelfinance.dto.ProjectContracts.AttachmentView;
import com.joelfinance.entities.PmAttachment;
import com.joelfinance.entities.PmProject;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.PmAttachmentRepository;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ProjectFileService {
    private static final Set<String> ALLOWED = Set.of("pdf", "docx", "xlsx", "csv", "png", "jpg", "jpeg", "zip");

    private final AppProperties properties;
    private final PmSupport support;
    private final PmAttachmentRepository attachmentRepository;

    public ProjectFileService(AppProperties properties, PmSupport support, PmAttachmentRepository attachmentRepository) {
        this.properties = properties;
        this.support = support;
        this.attachmentRepository = attachmentRepository;
    }

    @Transactional(readOnly = true)
    public java.util.List<AttachmentView> list(UserEntity user, UUID projectId) {
        support.project(user, projectId);
        return attachmentRepository.findByProject_IdOrderByCreatedAtDesc(projectId).stream().map(this::view).toList();
    }

    @Transactional
    public AttachmentView store(UserEntity user, UUID projectId, UUID taskId, MultipartFile file) {
        PmProject project = support.project(user, projectId);
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose a file");
        }
        if (file.getSize() > properties.getStorage().getMaxBytes()) {
            throw ApiException.badRequest("Files must be 20 MB or smaller");
        }
        String original = file.getOriginalFilename() == null ? "file" : Path.of(file.getOriginalFilename()).getFileName().toString();
        String extension = extension(original);
        if (!ALLOWED.contains(extension)) {
            throw ApiException.badRequest("Use PDF, DOCX, XLSX, CSV, PNG, JPG or ZIP");
        }
        UUID id = UUID.randomUUID();
        String key = user.getId() + "/" + id + "." + extension;
        Path path = Path.of(properties.getStorage().getDir()).resolve(key);
        try {
            Files.createDirectories(path.getParent());
            file.transferTo(path);
        } catch (IOException error) {
            throw ApiException.badRequest("The file could not be stored");
        }
        PmAttachment attachment = new PmAttachment();
        attachment.setProject(project);
        attachment.setTask(taskId == null ? null : support.task(user, taskId));
        attachment.setFileName(original);
        attachment.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        attachment.setSizeBytes(file.getSize());
        attachment.setStorageKey(key);
        attachment = attachmentRepository.save(attachment);
        support.activity(user, project, taskId, "ATTACHMENT_UPLOADED", "File uploaded: " + original);
        return view(attachment);
    }

    @Transactional(readOnly = true)
    public Stored download(UserEntity user, UUID id) {
        PmAttachment attachment = attachmentRepository.findByIdAndProject_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("File not found"));
        Path path = Path.of(properties.getStorage().getDir()).resolve(attachment.getStorageKey());
        if (!Files.exists(path)) {
            throw ApiException.notFound("File not found");
        }
        return new Stored(attachment.getFileName(), attachment.getContentType(), new FileSystemResource(path));
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        PmAttachment attachment = attachmentRepository.findByIdAndProject_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("File not found"));
        Path path = Path.of(properties.getStorage().getDir()).resolve(attachment.getStorageKey());
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // The database row is still removed so the workspace stays consistent.
        }
        attachmentRepository.delete(attachment);
    }

    private AttachmentView view(PmAttachment attachment) {
        return new AttachmentView(attachment.getId(), attachment.getTask() == null ? null : attachment.getTask().getId(),
                attachment.getFileName(), attachment.getContentType(), attachment.getSizeBytes(),
                attachment.getCreatedAt() == null ? null : attachment.getCreatedAt().toString());
    }

    private String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public record Stored(String filename, String contentType, Resource resource) {
    }
}

package com.crity.guard;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Crity's offline, on-demand file scanner. It only reads files the user selected
 * through Android's Storage Access Framework; it never launches another scanner.
 */
final class ScannerEngine {
    private static final long MAX_FILE_BYTES = 512L * 1024L * 1024L;
    private static final long MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L;
    private static final long MAX_ARCHIVE_ENTRY_BYTES = 128L * 1024L * 1024L;
    private static final int MAX_ARCHIVE_ENTRIES = 4000;
    private static final int MAX_TREE_DOCUMENTS = 20000;
    private static final int MAX_TREE_DEPTH = 24;
    private static final int MAX_TEXT_SAMPLE_BYTES = 1024 * 1024;
    private static final int BUFFER_SIZE = 64 * 1024;
    private static final int PROGRESS_INTERVAL_BYTES = 8 * 1024 * 1024;
    // Build the harmless test signature at runtime so scanning the Crity APK itself does not
    // match a contiguous signature string embedded in the scanner's own code.
    private static final String EICAR_TEXT = new StringBuilder()
            .append("X5O!P%@AP[4\\PZX54(P^)7CC)7}$")
            .append("EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
            .toString();
    private static final byte[] EICAR = EICAR_TEXT.getBytes(StandardCharsets.US_ASCII);
    private static final List<byte[]> SIGNATURES = Collections.unmodifiableList(Arrays.asList(
            EICAR,
            new String(EICAR, StandardCharsets.US_ASCII).getBytes(StandardCharsets.UTF_16LE),
            new String(EICAR, StandardCharsets.US_ASCII).getBytes(StandardCharsets.UTF_16BE)));
    private static final Set<String> SCRIPT_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".ps1", ".bat", ".cmd", ".vbs", ".vbe", ".js", ".jse", ".wsf", ".hta", ".py", ".sh"));
    private static final Set<String> ZIP_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".zip", ".jar", ".apk", ".docx", ".xlsx", ".pptx", ".odt", ".ods", ".odp"));
    private static final Set<String> UNSUPPORTED_ARCHIVE_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".7z", ".rar", ".gz", ".tgz", ".bz2", ".xz", ".tar"));

    interface ProgressListener {
        void onProgress(String message);
    }

    enum Verdict {
        CLEAN, SIGNATURE, SUSPICIOUS, ERROR, SKIPPED
    }

    static final class ItemResult {
        final Verdict verdict;
        final String reason;
        final long bytesRead;

        ItemResult(Verdict verdict, String reason, long bytesRead) {
            this.verdict = verdict;
            this.reason = reason;
            this.bytesRead = bytesRead;
        }
    }

    static final class Summary {
        int scanned;
        int notDetected;
        int signatureFindings;
        int suspiciousFindings;
        int errors;
        int skipped;
        boolean cancelled;
        final List<String> findings = new ArrayList<>();

        void add(String name, ItemResult result) {
            switch (result.verdict) {
                case CLEAN:
                    scanned++;
                    notDetected++;
                    break;
                case SIGNATURE:
                    scanned++;
                    signatureFindings++;
                    addFinding(name, "SIGNATURE MATCH — " + result.reason);
                    break;
                case SUSPICIOUS:
                    scanned++;
                    suspiciousFindings++;
                    addFinding(name, "REVIEW — " + result.reason);
                    break;
                case ERROR:
                    errors++;
                    addFinding(name, "UNREADABLE — " + result.reason);
                    break;
                case SKIPPED:
                    skipped++;
                    addFinding(name, "NOT FULLY SCANNED — " + result.reason);
                    break;
                default:
                    break;
            }
        }

        private void addFinding(String name, String text) {
            if (findings.size() < 100) {
                findings.add(name + "\n" + text);
            } else if (findings.size() == 100) {
                findings.add("Further results hidden in this view.");
            }
        }

        String headline() {
            return "Files checked: " + scanned + "  ·  Not detected: " + notDetected
                    + "  ·  Signature matches: " + signatureFindings
                    + "  ·  Review: " + suspiciousFindings
                    + "  ·  Errors: " + errors + "  ·  Skipped: " + skipped;
        }
    }

    private static final class Node {
        final String documentId;
        final String displayName;
        final int depth;

        Node(String documentId, String displayName, int depth) {
            this.documentId = documentId;
            this.displayName = displayName;
            this.depth = depth;
        }
    }

    private ScannerEngine() { }

    static Summary scanFiles(ContentResolver resolver, List<Uri> uris, AtomicBoolean cancelled,
                             ProgressListener progress) {
        Summary summary = new Summary();
        for (Uri uri : uris) {
            if (cancelled.get()) {
                summary.cancelled = true;
                break;
            }
            String name = displayName(resolver, uri);
            notify(progress, "Scanning " + name);
            scanUriInto(summary, resolver, uri, name, cancelled, progress);
        }
        summary.cancelled = summary.cancelled || cancelled.get();
        return summary;
    }

    static Summary scanTree(ContentResolver resolver, Uri treeUri, AtomicBoolean cancelled,
                            ProgressListener progress) {
        Summary summary = new Summary();
        ArrayDeque<Node> pending = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        try {
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            String rootName = displayName(resolver,
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId));
            pending.push(new Node(rootId, rootName, 0));
        } catch (RuntimeException exception) {
            summary.add(treeUri.toString(), new ItemResult(Verdict.ERROR,
                    safeMessage(exception), 0));
            return summary;
        }

        int discoveredCount = 1;
        while (!pending.isEmpty() && !cancelled.get()) {
            Node directory = pending.pop();
            if (!visited.add(directory.documentId)) {
                continue;
            }
            if (directory.depth > MAX_TREE_DEPTH) {
                summary.add(directory.displayName, new ItemResult(Verdict.SKIPPED,
                        "folder nesting exceeds the " + MAX_TREE_DEPTH + " level safety limit", 0));
                continue;
            }
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri, directory.documentId);
            String[] projection = {
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
            };
            try (Cursor cursor = resolver.query(childrenUri, projection, null, null, null)) {
                if (cursor == null) {
                    summary.add(directory.displayName, new ItemResult(Verdict.ERROR,
                            "the selected storage provider did not return folder contents", 0));
                    continue;
                }
                int idColumn = cursor.getColumnIndexOrThrow(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID);
                int nameColumn = cursor.getColumnIndexOrThrow(
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                int typeColumn = cursor.getColumnIndexOrThrow(
                        DocumentsContract.Document.COLUMN_MIME_TYPE);
                while (cursor.moveToNext() && !cancelled.get()) {
                    String childId = cursor.getString(idColumn);
                    String childName = cursor.getString(nameColumn);
                    String mimeType = cursor.getString(typeColumn);
                    if (childId == null) {
                        continue;
                    }
                    if (childName == null || childName.trim().isEmpty()) {
                        childName = "(unnamed item)";
                    }
                    if (++discoveredCount > MAX_TREE_DOCUMENTS) {
                        summary.add(directory.displayName + "/" + childName,
                                new ItemResult(Verdict.SKIPPED,
                                        "folder exceeds the " + MAX_TREE_DOCUMENTS
                                                + " item safety limit", 0));
                        pending.clear();
                        break;
                    }
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType)) {
                        if (directory.depth >= MAX_TREE_DEPTH) {
                            summary.add(directory.displayName + "/" + childName,
                                    new ItemResult(Verdict.SKIPPED,
                                            "folder nesting exceeds the " + MAX_TREE_DEPTH
                                                    + " level safety limit", 0));
                        } else {
                            pending.push(new Node(childId, directory.displayName + "/" + childName,
                                    directory.depth + 1));
                        }
                    } else {
                        Uri childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId);
                        String fullName = directory.depth == 0
                                ? childName : directory.displayName + "/" + childName;
                        notify(progress, "Scanning " + fullName);
                        scanUriInto(summary, resolver, childUri, childName, cancelled, progress,
                                fullName);
                    }
                }
            } catch (Exception exception) {
                summary.add(directory.displayName,
                        new ItemResult(Verdict.ERROR, safeMessage(exception), 0));
            }
        }
        summary.cancelled = cancelled.get();
        return summary;
    }

    private static void scanUriInto(Summary summary, ContentResolver resolver, Uri uri,
                                    String scanName, AtomicBoolean cancelled,
                                    ProgressListener progress) {
        scanUriInto(summary, resolver, uri, scanName, cancelled, progress, scanName);
    }

    private static void scanUriInto(Summary summary, ContentResolver resolver, Uri uri,
                                    String displayName, AtomicBoolean cancelled,
                                    ProgressListener progress, String resultName) {
        if (cancelled.get()) {
            summary.cancelled = true;
            return;
        }
        String extension = extensionOf(displayName);
        if (UNSUPPORTED_ARCHIVE_EXTENSIONS.contains(extension)) {
            summary.add(resultName, new ItemResult(Verdict.SKIPPED,
                    "this compressed archive format is not expanded by Crity", 0));
            return;
        }
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                summary.add(resultName, new ItemResult(Verdict.ERROR,
                        "the selected storage provider returned no file data", 0));
                return;
            }
            if (ZIP_EXTENSIONS.contains(extension)) {
                scanZipInto(summary, input, resultName, cancelled, progress);
            } else {
                summary.add(resultName, scanStream(input, displayName, cancelled,
                        MAX_FILE_BYTES, progress));
            }
        } catch (Exception exception) {
            summary.add(resultName, new ItemResult(Verdict.ERROR, safeMessage(exception), 0));
        }
    }

    private static void scanZipInto(Summary summary, InputStream input, String archiveName,
                                    AtomicBoolean cancelled, ProgressListener progress) {
        int entries = 0;
        long totalBytes = 0;
        boolean hadFiles = false;
        boolean stoppedEarly = false;
        String stopReason = null;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while (!cancelled.get() && (entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }
                hadFiles = true;
                if (++entries > MAX_ARCHIVE_ENTRIES) {
                    stoppedEarly = true;
                    stopReason = "archive exceeds the " + MAX_ARCHIVE_ENTRIES + " entry safety limit";
                    break;
                }
                String entryName = archiveName + "!" + entry.getName();
                notify(progress, "Scanning " + entryName);
                ItemResult result = scanStream(zip, entry.getName(), cancelled,
                        MAX_ARCHIVE_ENTRY_BYTES, progress);
                totalBytes += result.bytesRead;
                summary.add(entryName, result);
                if (result.verdict == Verdict.SIGNATURE || result.verdict == Verdict.ERROR
                        || result.verdict == Verdict.SKIPPED || cancelled.get()) {
                    stoppedEarly = true;
                    stopReason = cancelled.get()
                            ? "scan cancelled before all archive entries were checked"
                            : "archive scan stopped early; remaining entries were not checked";
                    break;
                }
                zip.closeEntry();
                if (totalBytes > MAX_ARCHIVE_BYTES) {
                    stoppedEarly = true;
                    stopReason = "archive exceeds the uncompressed data safety limit";
                    break;
                }
            }
            if (!hadFiles && !cancelled.get()) {
                summary.add(archiveName, new ItemResult(Verdict.CLEAN,
                        "archive contains no files", 0));
            }
        } catch (Exception exception) {
            summary.add(archiveName, new ItemResult(Verdict.ERROR,
                    "archive could not be read: " + safeMessage(exception), totalBytes));
            stoppedEarly = true;
            stopReason = "archive read failed; remaining entries were not checked";
        }
        if (stoppedEarly) {
            summary.add(archiveName, new ItemResult(Verdict.SKIPPED, stopReason, totalBytes));
        }
    }

    private static ItemResult scanStream(InputStream input, String name, AtomicBoolean cancelled,
                                         long maxBytes, ProgressListener progress) {
        byte[] buffer = new byte[BUFFER_SIZE];
        int carryLength = 0;
        byte[] carry = new byte[maxPatternLength() - 1];
        byte[] window = new byte[BUFFER_SIZE + carry.length];
        ByteArrayOutputStream textSample = isScript(name)
                ? new ByteArrayOutputStream(MAX_TEXT_SAMPLE_BYTES) : null;
        long total = 0;
        long lastProgress = 0;
        int read;
        try {
            while (!cancelled.get() && (read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    return new ItemResult(Verdict.SKIPPED,
                            "item exceeds the " + (maxBytes / (1024L * 1024L))
                                    + " MiB per-item safety limit", total);
                }
                int windowLength = carryLength + read;
                System.arraycopy(carry, 0, window, 0, carryLength);
                System.arraycopy(buffer, 0, window, carryLength, read);
                for (byte[] signature : SIGNATURES) {
                    if (indexOf(window, windowLength, signature) >= 0) {
                        return new ItemResult(Verdict.SIGNATURE,
                                "EICAR standard anti-malware test signature (harmless test pattern)",
                                total);
                    }
                }
                carryLength = Math.min(carry.length, windowLength);
                if (carryLength > 0) {
                    System.arraycopy(window, windowLength - carryLength, carry, 0, carryLength);
                }
                if (textSample != null && textSample.size() < MAX_TEXT_SAMPLE_BYTES) {
                    int take = Math.min(read, MAX_TEXT_SAMPLE_BYTES - textSample.size());
                    for (int i = 0; i < take; i++) {
                        int value = buffer[i] & 0xff;
                        if ((value >= 32 && value <= 126) || value == '\n' || value == '\r' || value == '\t') {
                            textSample.write(value);
                        }
                    }
                }
                if (total - lastProgress >= PROGRESS_INTERVAL_BYTES) {
                    notify(progress, "Scanning " + name + " (" + (total / (1024 * 1024)) + " MiB)");
                    lastProgress = total;
                }
            }
            if (cancelled.get()) {
                return new ItemResult(Verdict.SKIPPED, "scan cancelled", total);
            }
            String heuristic = textSample == null ? null : heuristicReason(textSample.toString(
                    StandardCharsets.US_ASCII.name()), name);
            if (heuristic != null) {
                return new ItemResult(Verdict.SUSPICIOUS, heuristic, total);
            }
            return new ItemResult(Verdict.CLEAN,
                    "no built-in Crity signature or supported heuristic matched", total);
        } catch (IOException exception) {
            return new ItemResult(Verdict.ERROR, safeMessage(exception), total);
        }
    }

    private static int maxPatternLength() {
        int max = 0;
        for (byte[] signature : SIGNATURES) {
            max = Math.max(max, signature.length);
        }
        return max;
    }

    private static int indexOf(byte[] data, int dataLength, byte[] pattern) {
        if (pattern.length == 0 || dataLength < pattern.length) {
            return -1;
        }
        byte first = pattern[0];
        int last = dataLength - pattern.length;
        for (int start = 0; start <= last; start++) {
            if (data[start] != first) {
                continue;
            }
            int index = 1;
            while (index < pattern.length && data[start + index] == pattern[index]) {
                index++;
            }
            if (index == pattern.length) {
                return start;
            }
        }
        return -1;
    }

    private static String heuristicReason(String content, String name) {
        String extension = extensionOf(name);
        if (!SCRIPT_EXTENSIONS.contains(extension)) {
            return null;
        }
        String text = content.toLowerCase(Locale.ROOT);
        List<String> groups = new ArrayList<>();
        boolean network = text.contains("down" + "loadstring")
                || text.contains("url" + "downloadtofile");
        boolean dynamicExecution = text.contains("invoke-" + "expression")
                || text.contains("wscript." + "shell");
        boolean obfuscation = text.contains("from" + "base64string")
                || text.contains("-encoded" + "command");
        boolean persistence = text.contains("currentversion" + "\\run")
                || text.contains("schtasks" + " /create");
        if (network) groups.add("network transfer");
        if (dynamicExecution) groups.add("dynamic execution");
        if (obfuscation) groups.add("obfuscation");
        if (persistence) groups.add("persistence");
        if (groups.size() < 2) {
            return null;
        }
        StringBuilder names = new StringBuilder();
        for (String group : groups) {
            if (names.length() > 0) names.append(" + ");
            names.append(group);
        }
        return "multiple script indicators were found (" + names
                + "); this is a heuristic, not a malware verdict";
    }

    private static boolean isScript(String name) {
        return SCRIPT_EXTENSIONS.contains(extensionOf(name));
    }

    private static String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (dot <= slash || dot < 0) return "";
        return name.substring(dot).toLowerCase(Locale.ROOT);
    }

    private static String displayName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } catch (Exception ignored) {
            // Some document providers do not expose OpenableColumns for tree roots.
        }
        return uri.getLastPathSegment() == null ? "selected item" : uri.getLastPathSegment();
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return exception.getClass().getSimpleName();
        }
        return message.length() > 180 ? message.substring(0, 180) : message;
    }

    private static void notify(ProgressListener listener, String message) {
        if (listener != null) listener.onProgress(message);
    }

    static boolean selfTest() {
        byte[] prefix = new byte[BUFFER_SIZE - 20];
        Arrays.fill(prefix, (byte) 'A');
        ByteArrayOutputStream boundarySample = new ByteArrayOutputStream();
        boundarySample.write(prefix, 0, prefix.length);
        boundarySample.write(EICAR, 0, EICAR.length);
        ItemResult boundaryResult = scanStream(new ByteArrayInputStream(boundarySample.toByteArray()),
                "self-test.com", new AtomicBoolean(false), BUFFER_SIZE + EICAR.length, null);
        if (boundaryResult.verdict != Verdict.SIGNATURE) return false;

        byte[] utf16 = EICAR_TEXT.getBytes(StandardCharsets.UTF_16LE);
        ItemResult utf16Result = scanStream(new ByteArrayInputStream(utf16), "self-test.txt",
                new AtomicBoolean(false), utf16.length + 16L, null);
        return utf16Result.verdict == Verdict.SIGNATURE;
    }
}

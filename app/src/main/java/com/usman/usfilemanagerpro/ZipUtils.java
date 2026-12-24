package com.usman.usfilemanagerpro;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.compress.PasswordRequiredException;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class ZipUtils {

    public interface ProgressListener {
        void onItem(String itemName);
    }

    public static class PasswordNeededException extends IOException {
        public PasswordNeededException(String message) {
            super(message);
        }
    }

    public static class WrongPasswordException extends IOException {
        public WrongPasswordException(String message) {
            super(message);
        }
    }

    public static boolean isZipEncrypted(File file) {
        if (file == null || !file.exists() || !FileUtils.isZip(file)) return false;
        try (ZipFile zf = new ZipFile(file)) {
            return zf.isEncrypted();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean compress(List<File> sources, File outputZip, String password,
                                   AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        if (sources == null || sources.isEmpty()) return false;
        if (outputZip.exists()) outputZip.delete();

        boolean usePassword = password != null && !password.isEmpty();
        ZipParameters params = new ZipParameters();
        params.setCompressionMethod(CompressionMethod.DEFLATE);
        params.setCompressionLevel(CompressionLevel.NORMAL);
        if (usePassword) {
            params.setEncryptFiles(true);
            params.setEncryptionMethod(EncryptionMethod.AES);
            params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        }

        try (ZipFile zf = usePassword
                ? new ZipFile(outputZip, password.toCharArray())
                : new ZipFile(outputZip)) {
            for (File src : sources) {
                if (cancelFlag != null && cancelFlag.get()) {
                    outputZip.delete();
                    return false;
                }
                if (listener != null) listener.onItem(src.getName());
                if (src.isDirectory()) {
                    zf.addFolder(src, params);
                } else {
                    zf.addFile(src, params);
                }
            }
        } catch (ZipException e) {
            outputZip.delete();
            throw new IOException("ZIP creation failed: " + e.getMessage(), e);
        }

        if (cancelFlag != null && cancelFlag.get()) {
            outputZip.delete();
            return false;
        }
        return outputZip.exists() && outputZip.length() > 0;
    }

    public static int extractArchive(File archiveFile, File destDir, String password,
                                     AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        if (archiveFile == null || !archiveFile.exists()) {
            throw new IOException("Archive file not found");
        }
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw new IOException("Cannot create destination folder");
        }

        String lower = archiveFile.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".zip")) {
            return extractZip(archiveFile, destDir, password, cancelFlag, listener);
        } else if (lower.endsWith(".7z")) {
            return extract7z(archiveFile, destDir, password, cancelFlag, listener);
        } else if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
            return extractTar(archiveFile, destDir, true, cancelFlag, listener);
        } else if (lower.endsWith(".tar")) {
            return extractTar(archiveFile, destDir, false, cancelFlag, listener);
        } else if (lower.endsWith(".gz")) {
            return extractSingleGz(archiveFile, destDir, cancelFlag, listener);
        } else {
            throw new IOException("Unsupported archive format: " + archiveFile.getName());
        }
    }

    private static int extractZip(File zipFile, File destDir, String password,
                                  AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        String canonicalDest = destDir.getCanonicalPath();
        boolean hasPass = password != null && !password.isEmpty();

        try (ZipFile zf = hasPass ? new ZipFile(zipFile, password.toCharArray()) : new ZipFile(zipFile)) {
            if (zf.isEncrypted() && !hasPass) {
                throw new PasswordNeededException("This ZIP file is password protected");
            }
            List<FileHeader> headers = zf.getFileHeaders();
            int count = 0;
            for (FileHeader fh : headers) {
                if (cancelFlag != null && cancelFlag.get()) break;
                String entryName = fh.getFileName();
                File checkFile = new File(destDir, entryName);
                String canonicalOut = checkFile.getCanonicalPath();
                if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                    throw new IOException("Blocked unsafe path in archive: " + entryName);
                }
                if (listener != null) listener.onItem(checkFile.getName());
                zf.extractFile(fh, destDir.getAbsolutePath());
                if (!fh.isDirectory()) count++;
            }
            return count;
        } catch (ZipException e) {
            if (e.getType() == ZipException.Type.WRONG_PASSWORD) {
                throw new WrongPasswordException("Incorrect ZIP password");
            }
            String msg = (e.getMessage() == null) ? "" : e.getMessage().toLowerCase(Locale.ROOT);
            if (msg.contains("password")) {
                throw hasPass
                        ? new WrongPasswordException("Incorrect ZIP password")
                        : new PasswordNeededException("This ZIP file requires a password");
            }
            throw new IOException("ZIP extract failed: " + e.getMessage(), e);
        }
    }

    private static int extract7z(File archiveFile, File destDir, String password,
                                 AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        String canonicalDest = destDir.getCanonicalPath();
        boolean hasPass = password != null && !password.isEmpty();
        int count = 0;

        try (SevenZFile sevenZ = hasPass
                ? new SevenZFile(archiveFile, password.toCharArray())
                : new SevenZFile(archiveFile)) {
            SevenZArchiveEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = sevenZ.getNextEntry()) != null) {
                if (cancelFlag != null && cancelFlag.get()) break;
                File outFile = new File(destDir, entry.getName());
                String canonicalOut = outFile.getCanonicalPath();
                if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                    throw new IOException("Blocked unsafe path in 7z: " + entry.getName());
                }
                if (listener != null) listener.onItem(outFile.getName());
                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                        int len;
                        while ((len = sevenZ.read(buffer, 0, buffer.length)) > 0) {
                            if (cancelFlag != null && cancelFlag.get()) break;
                            bos.write(buffer, 0, len);
                        }
                        bos.flush();
                    }
                    count++;
                }
            }
            return count;
        } catch (PasswordRequiredException e) {
            throw new PasswordNeededException("This 7z archive is password protected");
        } catch (IOException e) {
            String msg = (e.getMessage() == null) ? "" : e.getMessage().toLowerCase(Locale.ROOT);
            if (msg.contains("password") || msg.contains("crc") && hasPass) {
                throw hasPass
                        ? new WrongPasswordException("Incorrect 7z password")
                        : new PasswordNeededException("This 7z archive requires a password");
            }
            throw e;
        }
    }

    private static int extractTar(File archiveFile, File destDir, boolean isGzipped,
                                  AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        String canonicalDest = destDir.getCanonicalPath();
        int count = 0;

        try (FileInputStream fis = new FileInputStream(archiveFile);
             BufferedInputStream bis = new BufferedInputStream(fis);
             InputStream rawIn = isGzipped ? new GzipCompressorInputStream(bis) : bis;
             TarArchiveInputStream tis = new TarArchiveInputStream(rawIn)) {

            TarArchiveEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = tis.getNextTarEntry()) != null) {
                if (cancelFlag != null && cancelFlag.get()) break;
                File outFile = new File(destDir, entry.getName());
                String canonicalOut = outFile.getCanonicalPath();
                if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                    throw new IOException("Blocked unsafe path in TAR: " + entry.getName());
                }
                if (listener != null) listener.onItem(outFile.getName());
                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                        int len;
                        while ((len = tis.read(buffer)) > 0) {
                            if (cancelFlag != null && cancelFlag.get()) break;
                            bos.write(buffer, 0, len);
                        }
                        bos.flush();
                    }
                    count++;
                }
            }
        }
        return count;
    }

    private static int extractSingleGz(File gzFile, File destDir,
                                       AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        String name = gzFile.getName();
        String outName = name.toLowerCase(Locale.ROOT).endsWith(".gz")
                ? name.substring(0, name.length() - 3)
                : (name + ".out");
        if (outName.trim().isEmpty()) outName = "extracted_file";

        File outFile = FileUtils.getUniqueTargetFile(destDir, outName);
        if (listener != null) listener.onItem(outFile.getName());

        try (FileInputStream fis = new FileInputStream(gzFile);
             BufferedInputStream bis = new BufferedInputStream(fis);
             GzipCompressorInputStream gis = new GzipCompressorInputStream(bis);
             BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
            byte[] buffer = new byte[64 * 1024];
            int len;
            while ((len = gis.read(buffer)) > 0) {
                if (cancelFlag != null && cancelFlag.get()) {
                    outFile.delete();
                    return 0;
                }
                bos.write(buffer, 0, len);
            }
            bos.flush();
        }
        return 1;
    }
}

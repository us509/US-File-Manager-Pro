package com.usman.usfilemanagerpro;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipUtils {

    public interface ProgressListener {
        void onItem(String itemName);
    }

    public static boolean compress(List<File> sources, File outputZip,
                                   AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(outputZip)))) {
            for (File src : sources) {
                if (cancelFlag != null && cancelFlag.get()) {
                    outputZip.delete();
                    return false;
                }
                addToZip(src, src.getName(), zos, cancelFlag, listener);
            }
            zos.finish();
        }
        if (cancelFlag != null && cancelFlag.get()) {
            outputZip.delete();
            return false;
        }
        return true;
    }

    private static void addToZip(File file, String entryPath, ZipOutputStream zos,
                                 AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        if (cancelFlag != null && cancelFlag.get()) return;
        if (listener != null) listener.onItem(file.getName());

        if (file.isDirectory()) {
            String dirEntry = entryPath.endsWith("/") ? entryPath : entryPath + "/";
            zos.putNextEntry(new ZipEntry(dirEntry));
            zos.closeEntry();
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (cancelFlag != null && cancelFlag.get()) return;
                    addToZip(child, dirEntry + child.getName(), zos, cancelFlag, listener);
                }
            }
        } else {
            byte[] buffer = new byte[64 * 1024];
            try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(file))) {
                zos.putNextEntry(new ZipEntry(entryPath));
                int len;
                while ((len = bis.read(buffer)) > 0) {
                    if (cancelFlag != null && cancelFlag.get()) return;
                    zos.write(buffer, 0, len);
                }
                zos.closeEntry();
            }
        }
    }

    public static int extract(File zipFile, File destDir,
                              AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw new IOException("Cannot create output directory: " + destDir.getAbsolutePath());
        }
        String canonicalDest = destDir.getCanonicalPath();
        int extractedCount = 0;

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipFile)))) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zis.getNextEntry()) != null) {
                if (cancelFlag != null && cancelFlag.get()) break;

                File outFile = new File(destDir, entry.getName());
                String canonicalOut = outFile.getCanonicalPath();
                if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                    throw new IOException("Blocked unsafe ZIP path: " + entry.getName());
                }

                if (listener != null) listener.onItem(outFile.getName());

                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            if (cancelFlag != null && cancelFlag.get()) break;
                            bos.write(buffer, 0, len);
                        }
                        bos.flush();
                    }
                    extractedCount++;
                }
                zis.closeEntry();
            }
        }
        return extractedCount;
    }
}

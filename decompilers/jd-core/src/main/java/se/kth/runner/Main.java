package se.kth.runner;

import org.jd.core.v1.ClassFileToJavaSourceDecompiler;
import org.jd.core.v1.api.loader.Loader;
import org.jd.core.v1.api.loader.LoaderException;
import org.jd.core.v1.api.printer.Printer;

import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("Usage: Main <classFile> <outputDir> <cl> [classpath...]");
            System.exit(1);
        }
        File in = new File(args[0]);
        File outDir = new File(args[1]);
        String cl = args[2];

        String inPath = in.getAbsolutePath();
        String suffix = cl + ".class";
        File inBase = inPath.endsWith(suffix)
                ? new File(inPath.substring(0, inPath.length() - suffix.length()))
                : in.getParentFile();

        List<File> cpEntries = new ArrayList<>();
        for (int i = 3; i < args.length; i++) {
            File f = new File(args[i]);
            if (f.exists()) {
                cpEntries.add(f);
            }
        }

        Loader loader = new Loader() {
            private File resolve(String s) {
                return s.startsWith("/") ? new File(s) : new File(inBase, s + ".class");
            }

            @Override
            public byte[] load(String s) throws LoaderException {
                File file = resolve(s);
                if (file.exists() && file.isFile()) {
                    try {
                        return Files.readAllBytes(file.toPath());
                    } catch (IOException e) {
                        throw new LoaderException("'" + file.getAbsolutePath() + "' not found.");
                    }
                }
                String entryName = s + ".class";
                for (File cp : cpEntries) {
                    if (cp.isDirectory()) {
                        File f = new File(cp, entryName);
                        if (f.exists() && f.isFile()) {
                            try {
                                return Files.readAllBytes(f.toPath());
                            } catch (IOException e) {
                                throw new LoaderException("'" + f.getAbsolutePath() + "' not found.");
                            }
                        }
                    } else if (cp.isFile()) {
                        try (ZipFile zip = new ZipFile(cp)) {
                            ZipEntry entry = zip.getEntry(entryName);
                            if (entry != null) {
                                return zip.getInputStream(entry).readAllBytes();
                            }
                        } catch (IOException e) {
                            throw new LoaderException("Failed reading '" + cp.getAbsolutePath() + "'.");
                        }
                    }
                }
                throw new LoaderException("'" + s + "' not found.");
            }

            @Override
            public boolean canLoad(String s) {
                File file = resolve(s);
                if (file.exists() && file.isFile()) {
                    return true;
                }
                String entryName = s + ".class";
                for (File cp : cpEntries) {
                    if (cp.isDirectory()) {
                        File f = new File(cp, entryName);
                        if (f.exists() && f.isFile()) {
                            return true;
                        }
                    } else if (cp.isFile()) {
                        try (ZipFile zip = new ZipFile(cp)) {
                            if (zip.getEntry(entryName) != null) {
                                return true;
                            }
                        } catch (IOException ignored) {
                        }
                    }
                }
                return false;
            }
        };

        File outFile = new File(outDir, cl + ".java");
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        try (PrintStream ps = new PrintStream(outFile, StandardCharsets.UTF_8)) {
            Printer printer = new TextPrinter(ps);
            ClassFileToJavaSourceDecompiler decompiler = new ClassFileToJavaSourceDecompiler();
            decompiler.decompile(loader, printer, cl);
        }
    }

    private static class TextPrinter implements Printer {
        private final PrintStream ps;
        private int indentationCount = 0;
        private final StringBuilder sb = new StringBuilder();

        TextPrinter(PrintStream ps) {
            this.ps = ps;
        }

        @Override public void start(int maxLineNumber, int majorVersion, int minorVersion) { indentationCount = 0; }
        @Override public void end() { ps.print(sb.toString()); ps.flush(); }
        @Override public void printText(String text) { sb.append(text); }
        @Override public void printNumericConstant(String constant) { sb.append(constant); }
        @Override public void printStringConstant(String constant, String ownerInternalName) { sb.append(constant); }
        @Override public void printKeyword(String keyword) { sb.append(keyword); }
        @Override public void printDeclaration(int type, String internalTypeName, String name, String descriptor) {
            if (name != null) sb.append(name);
        }
        @Override public void printReference(int type, String internalTypeName, String name, String descriptor, String ownerInternalName) {
            if (name != null) sb.append(name);
        }
        @Override public void indent() { indentationCount++; }
        @Override public void unindent() { if (indentationCount > 0) indentationCount--; }
        @Override public void startLine(int lineNumber) {
            for (int i = 0; i < indentationCount; i++) sb.append("  ");
        }
        @Override public void endLine() { sb.append('\n'); }
        @Override public void extraLine(int count) {
            for (int i = 0; i < count; i++) sb.append('\n');
        }
        @Override public void startMarker(int type) {}
        @Override public void endMarker(int type) {}
    }
}

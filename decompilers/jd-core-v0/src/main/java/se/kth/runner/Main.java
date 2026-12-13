package se.kth.runner;

import jd.core.Decompiler;
import jd.core.loader.Loader;
import jd.core.loader.LoaderException;
import jd.core.preferences.Preferences;
import jd.core.printer.Printer;
import jd.core.process.DecompilerImpl;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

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

        Loader loader = new Loader() {
            private File resolve(String s) {
                String rel = s.endsWith(".class") ? s : s + ".class";
                return rel.startsWith("/") ? new File(rel) : new File(inBase, rel);
            }

            @Override
            public DataInputStream load(String s) throws LoaderException {
                File file = resolve(s);
                try {
                    return new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
                } catch (FileNotFoundException e) {
                    throw new LoaderException("'" + file.getAbsolutePath() + "' not found.");
                }
            }

            @Override
            public boolean canLoad(String s) {
                File file = resolve(s);
                return file.exists() && file.isFile();
            }
        };

        File outFile = new File(outDir, cl + ".java");
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        try (PrintStream ps = new PrintStream(outFile, StandardCharsets.UTF_8)) {
            Printer printer = new SimpleTextPrinter(ps);
            Decompiler decompiler = new DecompilerImpl();
            decompiler.decompile(new Preferences(), loader, printer, cl);
        }
    }

    private static class SimpleTextPrinter implements Printer {
        private final PrintStream ps;
        private int indent = 0;

        SimpleTextPrinter(PrintStream ps) {
            this.ps = ps;
        }

        @Override public void print(byte b) { ps.print(b); }
        @Override public void print(char c) { ps.print(c); }
        @Override public void print(int i) { ps.print(i); }
        @Override public void print(String s) { ps.print(s); }
        @Override public void printNumeric(String s) { ps.print(s); }
        @Override public void printString(String s, String scopeInternalName) { ps.print(s); }
        @Override public void printKeyword(String keyword) { ps.print(keyword); }
        @Override public void printJavaWord(String s) { ps.print(s); }
        @Override public void printType(String internalName, String name, String scopeInternalName) { ps.print(name); }
        @Override public void printTypeDeclaration(String internalName, String name) { ps.print(name); }
        @Override public void printTypeImport(String internalName, String name) { ps.print(name); }
        @Override public void printField(String internalName, String name, String descriptor, String scopeInternalName) { ps.print(name); }
        @Override public void printFieldDeclaration(String internalName, String name, String descriptor) { ps.print(name); }
        @Override public void printStaticField(String internalName, String name, String descriptor, String scopeInternalName) { ps.print(name); }
        @Override public void printStaticFieldDeclaration(String internalName, String name, String descriptor) { ps.print(name); }
        @Override public void printConstructor(String internalName, String name, String descriptor, String scopeInternalName) { ps.print(name); }
        @Override public void printConstructorDeclaration(String internalName, String name, String descriptor) { ps.print(name); }
        @Override public void printStaticConstructorDeclaration(String internalName, String name) { ps.print(name); }
        @Override public void printMethod(String internalName, String name, String descriptor, String scopeInternalName) { ps.print(name); }
        @Override public void printMethodDeclaration(String internalName, String name, String descriptor) { ps.print(name); }
        @Override public void printStaticMethod(String internalName, String name, String descriptor, String scopeInternalName) { ps.print(name); }
        @Override public void printStaticMethodDeclaration(String internalName, String name, String descriptor) { ps.print(name); }
        @Override public void start(int maxLineNumber, int majorVersion, int minorVersion) { indent = 0; }
        @Override public void end() { ps.flush(); }
        @Override public void indent() { indent++; }
        @Override public void desindent() { if (indent > 0) indent--; }
        @Override public void startOfLine(int lineNumber) {
            for (int i = 0; i < indent; i++) ps.print("  ");
        }
        @Override public void endOfLine() { ps.println(); }
        @Override public void extraLine(int count) {
            for (int i = 0; i < count; i++) ps.println();
        }
        @Override public void startOfComment() { ps.print("/*"); }
        @Override public void endOfComment() { ps.print("*/"); }
        @Override public void startOfJavadoc() { ps.print("/**"); }
        @Override public void endOfJavadoc() { ps.print("*/"); }
        @Override public void startOfXdoclet() {}
        @Override public void endOfXdoclet() {}
        @Override public void startOfError() { ps.print("/* ERROR: "); }
        @Override public void endOfError() { ps.print(" */"); }
        @Override public void startOfImportStatements() {}
        @Override public void endOfImportStatements() {}
        @Override public void startOfTypeDeclaration(String internalPath) {}
        @Override public void endOfTypeDeclaration() {}
        @Override public void startOfAnnotationName() {}
        @Override public void endOfAnnotationName() {}
        @Override public void startOfOptionalPrefix() {}
        @Override public void endOfOptionalPrefix() {}
        @Override public void debugStartOfLayoutBlock() {}
        @Override public void debugEndOfLayoutBlock() {}
        @Override public void debugStartOfSeparatorLayoutBlock() {}
        @Override public void debugEndOfSeparatorLayoutBlock(int min, int value, int max) {}
        @Override public void debugStartOfStatementsBlockLayoutBlock() {}
        @Override public void debugEndOfStatementsBlockLayoutBlock(int min, int value, int max) {}
        @Override public void debugStartOfInstructionBlockLayoutBlock() {}
        @Override public void debugEndOfInstructionBlockLayoutBlock() {}
        @Override public void debugStartOfCommentDeprecatedLayoutBlock() {}
        @Override public void debugEndOfCommentDeprecatedLayoutBlock() {}
        @Override public void debugMarker(String marker) {}
        @Override public void debugStartOfCaseBlockLayoutBlock() {}
        @Override public void debugEndOfCaseBlockLayoutBlock() {}
    }
}

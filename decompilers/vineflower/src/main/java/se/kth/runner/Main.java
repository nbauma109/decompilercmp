package se.kth.runner;

import org.jetbrains.java.decompiler.main.decompiler.ConsoleDecompiler;

import java.io.File;

public class Main {
    public static void main(String[] args) {
        if (args.length < 3) {
            System.err.println("Usage: Main <classFile> <outputDir> <cl> [classpath...]");
            System.exit(1);
        }
        File in = new File(args[0]);
        File outDir = new File(args[1]);
        String cl = args[2];
        int lastSlash = cl.lastIndexOf('/');
        File targetDir = lastSlash >= 0 ? new File(outDir, cl.substring(0, lastSlash)) : outDir;
        targetDir.mkdirs();
        ConsoleDecompiler.main(new String[]{in.getAbsolutePath(), targetDir.getAbsolutePath()});
    }
}

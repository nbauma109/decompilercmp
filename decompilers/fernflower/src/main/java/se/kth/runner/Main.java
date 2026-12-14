package se.kth.runner;

import org.jetbrains.java.decompiler.main.decompiler.ConsoleDecompiler;

import java.io.File;
import java.lang.reflect.Method;

public class Main {
    public static void main(String[] args) throws Exception {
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
        Method main = ConsoleDecompiler.class.getDeclaredMethod("main", String[].class);
        main.setAccessible(true);
        main.invoke(null, (Object) new String[]{in.getAbsolutePath(), targetDir.getAbsolutePath()});
    }
}

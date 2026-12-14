package se.kth;

import org.apache.commons.io.FileUtils;
import org.apache.maven.shared.invoker.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Project {
    static File mavenHome = detectMavenHome();
    static String targetJavaHome = System.getenv("TARGET_JAVA_HOME");
    static File tmpDir = new File("tmp");
    static int testExecutionTimeOut = 5 * 60; // 5 minutes in seconds

    static String compileGoal = "compile";

    private static final Pattern TESTSUITE_TESTS_PATTERN = Pattern.compile("<testsuite[^>]*\\btests=\"(\\d+)\"");
    private static final Pattern TESTSUITE_FAILURES_PATTERN = Pattern.compile("<testsuite[^>]*\\bfailures=\"(\\d+)\"");
    private static final Pattern TESTSUITE_ERRORS_PATTERN = Pattern.compile("<testsuite[^>]*\\berrors=\"(\\d+)\"");
    private static final Pattern JAVAC_ERROR_SUMMARY_PATTERN = Pattern.compile("^(\\d+)\\s+errors?$");

    File originalDir;
    File workingDir;
    String pathToSources;
    List<String> classes;
    Map<String, String> tests;
    File report;
    String projectName;
    String compilerId;
    String[] classpath;
    int baselineTotalTests = 0;

    public Project(String pathToProject) {
        this(pathToProject, "src/main/java");
    }

    public Project(String pathToProject, String pathToSources) {
        this(pathToProject, pathToSources, "javac");
    }

    public Project(String pathToProject, String pathToSources, String compilerId) {
        originalDir = new File(pathToProject);
        this.pathToSources = pathToSources;
        projectName = originalDir.getName();
        this.compilerId = compilerId;
        System.setProperty("nolabel", "true");
    }

    private static File detectMavenHome() {
        for (String env : new String[]{"MAVEN_HOME", "M2_HOME"}) {
            String val = System.getenv(env);
            if (val != null && !val.isEmpty()) {
                File f = new File(val);
                if (f.exists()) return f;
            }
        }
        String prop = System.getProperty("maven.home");
        if (prop != null && !prop.isEmpty()) {
            File f = new File(prop);
            if (f.exists()) return f;
        }
        try {
            Process p = new ProcessBuilder("which", "mvn").start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line = br.readLine();
                if (line != null && !line.isEmpty()) {
                    Path mvnBin = Paths.get(line).toRealPath();
                    Path home = mvnBin.getParent().getParent();
                    if (Files.exists(home)) {
                        return home.toFile();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return new File("/usr/share/maven");
    }

    public void run(Decompiler dc, File outputDir) throws IOException, JSONException {
        classes = getClasses();
        run(dc, classes, outputDir, false);
    }

    public void run(Decompiler dc, List<String> classesToRun, File outputDir, boolean debug) throws IOException, JSONException {
        run(dc, classesToRun, outputDir, debug, null);
    }

    public void run(Decompiler dc, List<String> classesToRun, File outputDir, boolean debug, File customReport) throws IOException, JSONException {
        workingDir = new File(tmpDir, originalDir.getName());
        if (workingDir.exists()) {
            FileUtils.deleteDirectory(workingDir);
        }
        FileUtils.copyDirectory(originalDir, workingDir);

        tests = loadTests();
        if (tests == null) {
            tests = new HashMap<>();
            for (String cl : classesToRun) {
                tests.put(cl, "*");
            }
        }

        // mvn compile original
        compile(originalDir, true);

        // read classpath (write classpath.txt in workingDir so originalDir stays clean for rat-check)
        buildClassPath(workingDir);

        // measure baseline total test count (also compiles tests once)
        baselineTotalTests = measureBaselineTotalTests();

        if (!debug) {
            report = new File(outputDir, projectName + ":" + dc.getName() + ":" + compilerId + ":report.csv");
            FileUtils.write(report, "Class,isDecompilable,distanceToOriginal,nbNodesOriginal,isRecompilable,bytecodeDistance,passTests,recompilationErrors,testFailures\n", StandardCharsets.UTF_8, false);
        }
        if (customReport != null) {
            report = customReport;
        }

        int totalRecompilationErrors = 0;
        int totalTestFailures = 0;

        for (String cl : classesToRun) {
            boolean isDecompilable = false;
            int distance = Integer.MIN_VALUE;
            int nbNodes = Integer.MIN_VALUE;
            boolean isReCompilable = false;
            int byteCodeDistance = Integer.MIN_VALUE;
            boolean passTests = false;
            int recompilationErrors = 0;
            int testFailures = Math.max(1, baselineTotalTests);

            // init
            removeClass(cl);

            isDecompilable = decompile(dc, cl);
            if (isDecompilable) {
                distance = compare(cl);
                nbNodes = getNbNode(cl);
                if ("javac".equals(compilerId)) {
                    recompilationErrors = compileWithJavac(workingDir);
                    isReCompilable = (recompilationErrors == 0);
                } else {
                    isReCompilable = compile(workingDir, false);
                    recompilationErrors = isReCompilable ? 0 : 1;
                }
                if (isReCompilable) {
                    byteCodeDistance = compareByteCode(cl);
                    testFailures = runTestsAndCountFailures(tests.get(cl));
                    passTests = (testFailures == 0);
                } else {
                    testFailures = Math.max(1, baselineTotalTests);
                }
            } else {
                recompilationErrors = 1;
                testFailures = Math.max(1, baselineTotalTests);
            }

            totalRecompilationErrors += recompilationErrors;
            totalTestFailures += testFailures;

            // report
            if (!debug || customReport != null) {
                report(cl, isDecompilable, distance, nbNodes, isReCompilable, byteCodeDistance,
                        (tests.get(cl) == null) ? "NA" : ("" + passTests),
                        recompilationErrors, testFailures);
            }

            // clean up
            if (!debug || customReport != null) {
                restore(cl);
            }
        }

        if (!debug) {
            File summaryFile = new File(outputDir, projectName + "-" + dc.getName() + "-" + compilerId + "-summary.json");
            JSONObject summary = new JSONObject();
            summary.put("project", projectName);
            summary.put("decompiler", dc.getName());
            summary.put("compiler", compilerId);
            summary.put("classes", classesToRun.size());
            summary.put("baselineTotalTests", baselineTotalTests);
            summary.put("recompilationErrors", totalRecompilationErrors);
            summary.put("testFailures", totalTestFailures);
            FileUtils.write(summaryFile, summary.toString(2) + "\n", StandardCharsets.UTF_8, false);
        }
    }

    /**
     * Whole-project mode: decompiles all classes at once, compiles the project once
     * with eager javac error reporting, and runs the test suite once if compilation succeeds.
     */
    public void runWholeProject(Decompiler dc, File outputDir) throws IOException, JSONException {
        classes = getClasses();
        workingDir = new File(tmpDir, originalDir.getName());
        if (workingDir.exists()) {
            FileUtils.deleteDirectory(workingDir);
        }
        FileUtils.copyDirectory(originalDir, workingDir);

        compile(originalDir, true);
        buildClassPath(workingDir);
        baselineTotalTests = measureBaselineTotalTests();

        int missingDecompilations = 0;
        for (String cl : classes) {
            removeClass(cl);
            if (!decompile(dc, cl)) {
                missingDecompilations++;
            }
        }

        // Remove only compiled .class files in workingDir/target/classes (preserve copied resources)
        File workingClasses = new File(workingDir, "target/classes");
        if (workingClasses.exists()) {
            try (Stream<Path> walk = Files.walk(workingClasses.toPath())) {
                walk.filter(p -> p.toString().endsWith(".class"))
                        .forEach(p -> FileUtils.deleteQuietly(p.toFile()));
            }
        }
        File surefireDir = new File(workingDir, "target/surefire-reports");
        FileUtils.deleteQuietly(surefireDir);

        int recompilationErrors = compileWithJavac(workingDir);
        int testFailures;
        if (recompilationErrors == 0 && missingDecompilations == 0) {
            testFailures = runTestsAndCountFailures("*");
        } else {
            if (recompilationErrors == 0) {
                recompilationErrors = missingDecompilations;
            }
            testFailures = Math.max(1, baselineTotalTests);
        }

        File summaryFile = new File(outputDir, projectName + "-" + dc.getName() + "-" + compilerId + "-summary.json");
        JSONObject summary = new JSONObject();
        summary.put("project", projectName);
        summary.put("decompiler", dc.getName());
        summary.put("compiler", compilerId);
        summary.put("classes", classes.size());
        summary.put("missingDecompilations", missingDecompilations);
        summary.put("baselineTotalTests", baselineTotalTests);
        summary.put("recompilationErrors", recompilationErrors);
        summary.put("testFailures", testFailures);
        FileUtils.write(summaryFile, summary.toString(2) + "\n", StandardCharsets.UTF_8, false);

        System.out.println("WholeProject " + projectName + " [" + dc.getName() + "] " +
                "classes: " + classes.size() +
                ", missing: " + missingDecompilations +
                ", recompilationErrors: " + recompilationErrors +
                ", testFailures: " + testFailures + "/" + baselineTotalTests);
    }

    public boolean compile(File dir, boolean clean) {
        File pomFile = new File(dir, "pom.xml");
        InvocationRequest request = new DefaultInvocationRequest();
        request.setBatchMode(true);
        request.addShellEnvironment("MAVEN_ARGS", "-ntp");
        if (targetJavaHome != null && !targetJavaHome.isEmpty()) {
            request.addShellEnvironment("JAVA_HOME", targetJavaHome);
        }
        request.setPomFile(pomFile);
        if (!clean) {
            request.setGoals(Collections.singletonList(compileGoal));
        } else {
            List<String> goals = new LinkedList<>();
            goals.add("clean");
            goals.add(compileGoal);
            request.setGoals(goals);
        }

        Properties properties = new Properties();
        properties.setProperty("maven.compiler.compilerId", compilerId);
        properties.setProperty("rat.skip", "true");
        if ("javac".equals(compilerId)) {
            properties.setProperty("maven.compiler.compilerArgs", "-Xmaxerrs,10000,-XDcompilePolicy=simple,-XDshould-stop.ifError=FLOW");
        }
        request.setProperties(properties);

        request.getOutputHandler(System.out::println);
        request.getErrorHandler(System.out::println);

        Invoker invoker = new DefaultInvoker();
        invoker.setMavenHome(mavenHome);
        invoker.setWorkingDirectory(dir);
        invoker.setErrorHandler(System.out::println);
        invoker.setOutputHandler(System.out::println);
        try {
            InvocationResult result = invoker.execute(request);
            return result.getExitCode() == 0;
        } catch (MavenInvocationException e) {
            return false;
        }
    }

    public boolean compileTests(File dir) {
        File pomFile = new File(dir, "pom.xml");
        InvocationRequest request = new DefaultInvocationRequest();
        request.setBatchMode(true);
        request.addShellEnvironment("MAVEN_ARGS", "-ntp");
        request.setPomFile(pomFile);
        request.setGoals(Collections.singletonList("test-compile"));

        Properties properties = new Properties();
        properties.setProperty("maven.compiler.compilerId", compilerId);
        properties.setProperty("rat.skip", "true");
        request.setProperties(properties);

        request.getOutputHandler(System.out::println);
        request.getErrorHandler(System.out::println);

        Invoker invoker = new DefaultInvoker();
        invoker.setMavenHome(mavenHome);
        invoker.setWorkingDirectory(dir);
        invoker.setErrorHandler(System.out::println);
        invoker.setOutputHandler(System.out::println);
        try {
            InvocationResult result = invoker.execute(request);
            return result.getExitCode() == 0;
        } catch (MavenInvocationException e) {
            return false;
        }
    }

    private String detectJavaLevel(File pomFile) {
        if (pomFile.exists()) {
            try {
                String content = FileUtils.readFileToString(pomFile, StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("<(?:maven\\.compiler\\.source|maven\\.compiler\\.release|source)>([^<]+)</").matcher(content);
                if (m.find()) {
                    String val = m.group(1).trim();
                    if (!val.startsWith("${") && (val.equals("1.8") || val.equals("8") || val.equals("11") || val.equals("17") || val.equals("21"))) {
                        return val;
                    }
                }
            } catch (IOException ignored) {
            }
        }
        return "1.8";
    }

    /**
     * Runs javac directly with eager error reporting flags
     * (-Xmaxerrs 10000 -XDcompilePolicy=simple -XDshould-stop.ifError=FLOW)
     * so all errors are reported upfront instead of lazy/capped reporting.
     * Returns 0 if compilation succeeded, or >= 1 error count if it failed.
     */
    public int compileWithJavac(File dir) {
        try {
            File srcDir = new File(dir, pathToSources);
            if (!srcDir.exists()) {
                return 1;
            }
            List<String> javaFiles;
            try (Stream<Path> walk = Files.walk(srcDir.toPath())) {
                javaFiles = walk.filter(p -> p.toString().endsWith(".java"))
                        .map(Path::toAbsolutePath)
                        .map(Path::toString)
                        .collect(Collectors.toList());
            }
            if (javaFiles.isEmpty()) {
                return 1;
            }

            File classesDir = new File(dir, "target/classes");
            classesDir.mkdirs();

            String javacBin = (targetJavaHome != null && !targetJavaHome.isEmpty())
                    ? targetJavaHome + File.separator + "bin" + File.separator + "javac"
                    : "javac";
            List<String> cmd = new ArrayList<>();
            cmd.add(javacBin);
            if (targetJavaHome == null || targetJavaHome.isEmpty()) {
                String javaLevel = detectJavaLevel(new File(dir, "pom.xml"));
                cmd.add("-source");
                cmd.add(javaLevel);
                cmd.add("-target");
                cmd.add(javaLevel);
            }
            cmd.add("-Xmaxerrs");
            cmd.add("10000");
            cmd.add("-XDcompilePolicy=simple");
            cmd.add("-XDshould-stop.ifError=FLOW");
            cmd.add("-proc:none");
            if (classpath != null && classpath.length > 0) {
                String origClasses = originalDir.getCanonicalPath() + File.separator + "target" + File.separator + "classes";
                String filteredCp = Arrays.stream(classpath)
                        .filter(cp -> !cp.equals(origClasses))
                        .collect(Collectors.joining(File.pathSeparator));
                if (!filteredCp.isEmpty()) {
                    cmd.add("-cp");
                    cmd.add(filteredCp);
                }
            }
            cmd.add("-sourcepath");
            cmd.add(srcDir.getAbsolutePath());
            cmd.add("-d");
            cmd.add(classesDir.getAbsolutePath());
            cmd.addAll(javaFiles);

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();

            int diagnosticCount = 0;
            int summaryCount = -1;
            List<String> outputLines = new ArrayList<>();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (outputLines.size() < 200) {
                        outputLines.add(line);
                    }
                    if (line.contains(": error: ")) {
                        diagnosticCount++;
                    }
                    Matcher m = JAVAC_ERROR_SUMMARY_PATTERN.matcher(line.trim());
                    if (m.matches()) {
                        summaryCount = Integer.parseInt(m.group(1));
                    }
                }
            }
            int exitCode = p.waitFor();
            if (exitCode == 0) {
                return 0;
            }
            for (String outLine : outputLines) {
                System.err.println(outLine);
            }
            if (summaryCount >= 0) {
                return Math.max(1, summaryCount);
            }
            return Math.max(1, diagnosticCount);
        } catch (Exception e) {
            return 1;
        }
    }

    private int measureBaselineTotalTests() {
        File surefireDir = new File(workingDir, "target/surefire-reports");
        FileUtils.deleteQuietly(surefireDir);
        invokeMavenGoal(workingDir, "test", "*");
        int total = parseSurefireTotalTests(surefireDir);
        FileUtils.deleteQuietly(surefireDir);
        return total;
    }

    public int runTestsAndCountFailures(String testFilter) {
        if (testFilter == null) {
            System.err.println("No tests found for current class");
            return 0;
        }
        File surefireDir = new File(workingDir, "target/surefire-reports");
        FileUtils.deleteQuietly(surefireDir);
        boolean exitZero = invokeMavenGoal(workingDir, "surefire:test", testFilter);
        if (!surefireDir.exists()) {
            return exitZero ? 0 : Math.max(1, baselineTotalTests);
        }
        int failures = parseSurefireFailures(surefireDir);
        if (failures < 0) {
            return exitZero ? 0 : Math.max(1, baselineTotalTests);
        }
        return failures;
    }

    private boolean invokeMavenGoal(File dir, String goal, String testFilter) {
        File pomFile = new File(dir, "pom.xml");
        InvocationRequest request = new DefaultInvocationRequest();
        request.setBatchMode(true);
        request.addShellEnvironment("MAVEN_ARGS", "-ntp");
        if (targetJavaHome != null && !targetJavaHome.isEmpty()) {
            request.addShellEnvironment("JAVA_HOME", targetJavaHome);
        }
        request.setPomFile(pomFile);
        request.setGoals(Collections.singletonList(goal));
        request.setTimeoutInSeconds(testExecutionTimeOut);

        Properties properties = new Properties();
        if (testFilter != null && !testFilter.equalsIgnoreCase("*")) {
            properties.setProperty("test", testFilter);
        }
        properties.setProperty("maven.test.failure.ignore", "true");
        request.setProperties(properties);

        request.getOutputHandler(System.out::println);
        request.getErrorHandler(System.out::println);

        Invoker invoker = new DefaultInvoker();
        invoker.setMavenHome(mavenHome);
        invoker.setWorkingDirectory(dir);
        invoker.setErrorHandler(System.out::println);
        invoker.setOutputHandler(System.out::println);
        try {
            InvocationResult result = invoker.execute(request);
            return result.getExitCode() == 0;
        } catch (MavenInvocationException e) {
            return false;
        }
    }

    private int parseSurefireTotalTests(File surefireDir) {
        File[] files = surefireDir.listFiles((d, name) -> name.startsWith("TEST-") && name.endsWith(".xml"));
        if (files == null || files.length == 0) {
            return 0;
        }
        int total = 0;
        for (File f : files) {
            try {
                String content = FileUtils.readFileToString(f, StandardCharsets.UTF_8);
                Matcher m = TESTSUITE_TESTS_PATTERN.matcher(content);
                if (m.find()) {
                    total += Integer.parseInt(m.group(1));
                }
            } catch (IOException ignored) {
            }
        }
        return total;
    }

    private int parseSurefireFailures(File surefireDir) {
        File[] files = surefireDir.listFiles((d, name) -> name.startsWith("TEST-") && name.endsWith(".xml"));
        if (files == null || files.length == 0) {
            return -1;
        }
        int totalFailures = 0;
        for (File f : files) {
            try {
                String content = FileUtils.readFileToString(f, StandardCharsets.UTF_8);
                Matcher mf = TESTSUITE_FAILURES_PATTERN.matcher(content);
                if (mf.find()) {
                    totalFailures += Integer.parseInt(mf.group(1));
                }
                Matcher me = TESTSUITE_ERRORS_PATTERN.matcher(content);
                if (me.find()) {
                    totalFailures += Integer.parseInt(me.group(1));
                }
            } catch (IOException ignored) {
            }
        }
        return totalFailures;
    }

    public void buildClassPath(File dir) {
        File classpathFile = new File(dir, "classpath.txt");
        if (!classpathFile.exists()) {
            File pomFile = new File(dir, "pom.xml");
            InvocationRequest request = new DefaultInvocationRequest();
            request.setBatchMode(true);
            request.addShellEnvironment("MAVEN_ARGS", "-ntp");
            if (targetJavaHome != null && !targetJavaHome.isEmpty()) {
                request.addShellEnvironment("JAVA_HOME", targetJavaHome);
            }
            request.setPomFile(pomFile);
            request.setGoals(Collections.singletonList("dependency:build-classpath"));
            Properties properties = new Properties();
            properties.setProperty("mdep.outputFile", classpathFile.getAbsolutePath());
            request.setProperties(properties);

            request.getOutputHandler(System.out::println);
            request.getErrorHandler(System.out::println);

            Invoker invoker = new DefaultInvoker();
            invoker.setMavenHome(mavenHome);
            invoker.setWorkingDirectory(dir);
            invoker.setErrorHandler(System.out::println);
            invoker.setOutputHandler(System.out::println);
            try {
                invoker.execute(request);
            } catch (MavenInvocationException ignored) {
            }
        }
        List<String> classpathElements = new ArrayList<>();
        try {
            classpathElements.add(originalDir.getCanonicalPath() + "/target/classes");
        } catch (IOException e) {
            e.printStackTrace();
        }

        try (BufferedReader br = new BufferedReader(new FileReader(classpathFile))) {
            StringBuilder sb = new StringBuilder();
            String line = br.readLine();
            while (line != null) {
                sb.append(line);
                line = br.readLine();
            }
            if (!"".equals(sb.toString())) {
                String[] cp = sb.toString().split(File.pathSeparator);
                for (String cpe : cp) {
                    if (!classpathElements.contains(cpe)) {
                        classpathElements.add(cpe);
                    }
                }
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }

        classpath = classpathElements.toArray(new String[0]);
    }

    public boolean test(String tests, boolean debug) {
        return runTestsAndCountFailures(tests) == 0;
    }

    public void removeClass(String cl) {
        File src = new File(workingDir, "src/main/java/" + cl + ".java");
        src.delete();
    }

    public void restore(String cl) throws IOException {
        File src = new File(originalDir, "src/main/java/" + cl + ".java");
        File nsrc = new File(workingDir, "src/main/java/" + cl + ".java");

        FileUtils.copyFile(src, nsrc);
    }

    public boolean decompile(Decompiler dc, String cl) {
        File bc = new File(originalDir, "target/classes/" + cl + ".class");
        File output = new File(workingDir, "src/main/java/");
        boolean dcRes = dc.decompile(bc, output, cl, classpath);
        File expected = new File(workingDir, "src/main/java/" + cl + ".java");
        return dcRes && expected.exists();
    }

    public int compare(String cl) {
        File src = new File(originalDir, "src/main/java/" + cl + ".java");
        File nsrc = new File(workingDir, "src/main/java/" + cl + ".java");
        return new GumtreeASTDiff().compare(src, nsrc);
    }

    public int compareByteCode(String cl) {
        File originalByteCode = new File(originalDir, "target/classes/" + cl + ".class");
        File nByteCode = new File(workingDir, "target/classes/" + cl + ".class");
        return ByteCodeDiff.compare(originalByteCode, nByteCode);
    }

    public int getNbNode(String cl) {
        File src = new File(originalDir, "src/main/java/" + cl + ".java");
        return new GumtreeASTDiff().getNbNode(src);
    }

    public void report(String cl, boolean isDecompilable, int distance, int nbNodes, boolean isRecompilable, int byteCodeDistance, String passTests, int recompilationErrors, int testFailures) throws IOException {
        FileUtils.write(report, cl + "," +
                isDecompilable + "," +
                (distance < 0 ? "NA" : distance) + "," +
                (nbNodes < 0 ? "NA" : nbNodes) + "," +
                isRecompilable + "," +
                (byteCodeDistance < 0 ? "NA" : byteCodeDistance) + "," +
                passTests + "," +
                recompilationErrors + "," +
                testFailures + "\n",
                StandardCharsets.UTF_8,
                true);

        System.out.println("Class " + cl + " dc: " + isDecompilable +
                ", dist: " + distance +
                ", nbNodes: " + nbNodes +
                ", rc: " + isRecompilable +
                ", byteCodeDistance: " + byteCodeDistance +
                ", tests: " + passTests +
                ", recompilationErrors: " + recompilationErrors +
                ", testFailures: " + testFailures);
    }

    public Map<String, String> loadTests() throws JSONException, IOException {
        try {
            Map<String, String> tests = new HashMap<>();
            String jsonString = FileUtils.readFileToString(new File(originalDir, "tie-report.json"), StandardCharsets.UTF_8);

            JSONObject testRaw = new JSONObject(jsonString);
            JSONArray classList = testRaw.getJSONArray("methodList");
            for (int i = 0; i < classList.length(); i++) {
                JSONObject cl = classList.getJSONObject(i);
                String clName = cl.getString("method").replace(".", "/");
                JSONArray clTests = cl.getJSONArray("called-in");
                StringBuilder testList = new StringBuilder();
                for (int j = 0; j < clTests.length(); j++) {
                    if (j != 0) testList.append(",");
                    testList.append(clTests.getString(j));
                }
                if (testList.length() > 0) {
                    tests.put(clName, testList.toString());
                }
            }
            return tests;
        } catch (Exception e) {
            System.err.println(e.getMessage());
        }
        return null;
    }

    public List<String> getClasses() {
        File srcDir = new File(originalDir, pathToSources);

        List<String> result = new LinkedList<>();
        try (Stream<Path> walk = Files.walk(Paths.get(srcDir.toURI()))) {
            result = walk.map(Path::toString)
                    .filter(f -> f.endsWith(".java") && !f.endsWith("package-info.java"))
                    .map(s -> s.replace(srcDir.getAbsolutePath() + "/", "").replace(".java", ""))
                    .collect(Collectors.toList());
        } catch (IOException e) {
            e.printStackTrace();
        }
        return result;
    }
}

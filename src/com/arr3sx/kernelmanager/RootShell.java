package com.arr3sx.kernelmanager;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;

public final class RootShell {

    private RootShell() {}

    public static final class Result {
        public final int exitCode;
        public final String stdout;
        public final String stderr;

        public Result(int exitCode, String stdout, String stderr) {
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.stderr = stderr;
        }

        public boolean ok() {
            return exitCode == 0;
        }
    }

    public static Result exec(String command) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (out.length() > 0) out.append('\n');
                    out.append(line);
                }
            }
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (err.length() > 0) err.append('\n');
                    err.append(line);
                }
            }
            int code = process.waitFor();
            return new Result(code, out.toString(), err.toString());
        } catch (Exception e) {
            return new Result(-1, "", e.getMessage() != null ? e.getMessage() : "exec error");
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    public static boolean writeNode(String path, String value) {
        String safeVal = value.replace("'", "");
        Result r = exec("printf '%s' '" + safeVal + "' > " + path);
        return r.ok();
    }

    public static String readNode(String path) {
        Result r = exec("cat " + path + " 2>/dev/null");
        return r.ok() ? r.stdout.trim() : "";
    }
}

package org.example;


import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class Main {

    public record CommandResult(int exitCode, String output, String error) {}

    public static CommandResult execute(String... command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        Process process = pb.start();

        // Read stdout and stderr concurrently
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<String> outputFuture = executor.submit(() -> readStream(process.getInputStream()));
        Future<String> errorFuture = executor.submit(() -> readStream(process.getErrorStream()));

        int exitCode = process.waitFor();
        String output = outputFuture.get();
        String error = errorFuture.get();

        executor.shutdown();

        return new CommandResult(exitCode, output, error);
    }

    private static String readStream(InputStream inputStream) throws IOException {
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line).append("\n");
            }
        }
        return result.toString();
    }

    public static void main(String[] args) throws Exception {
        // Create container and capture the container ID
        CommandResult result = execute("buildah", "from", "fedora");
        String containerId = result.output.trim();
        System.out.println("Container ID: " + containerId);

        // Run commands in the container
        execute("buildah", "run", containerId, "dnf", "install", "-y", "httpd");

        // Configure the container
        execute("buildah", "config", "--port", "80", containerId);
        execute("buildah", "config", "--workingdir", "/var/www/html", containerId);

        // Commit to new image
        execute("buildah", "commit", containerId, "my-httpd-image:v1.0");

        // Cleanup - remove container
        execute("buildah", "rm", containerId);

        System.out.println("Image created successfully!");
    }
}
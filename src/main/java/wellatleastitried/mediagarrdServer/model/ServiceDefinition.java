package wellatleastitried.mediagarrdServer.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

public record ServiceDefinition(String name, List<String> paths, List<String> excludes) {

    public static final int MAX_PATHS = 32;
    public static final int MAX_PATH_LENGTH = 4096;
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}");

    public ServiceDefinition {
        name = name == null ? "" : name.strip();
        paths = normalize(paths);
        excludes = normalize(excludes);
    }

    public ServiceDefinition(String name, List<String> paths) {
        this(name, paths, List.of());
    }

    public ServiceDefinition withExcludes(List<String> newExcludes) {
        return new ServiceDefinition(name, paths, newExcludes);
    }

    public ServiceDefinition validate() {
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException(
                "Service name must be 1-64 characters of letters, digits, '.', '_' or '-' and start with a letter or digit");
        }
        if (paths.isEmpty()) {
            throw new IllegalArgumentException("Service '" + name + "' needs at least one path");
        }
        if (paths.size() > MAX_PATHS) {
            throw new IllegalArgumentException("Service '" + name + "' has more than " + MAX_PATHS + " paths");
        }
        if (excludes.size() > MAX_PATHS) {
            throw new IllegalArgumentException("Service '" + name + "' has more than " + MAX_PATHS + " excluded paths");
        }
        paths.forEach(path -> validateLocation("Path", path));
        for (String exclude : excludes) {
            validateLocation("Excluded path", exclude);
            if (paths.contains(exclude)) {
                throw new IllegalArgumentException("Excluded path must not be one of the service's paths: " + exclude);
            }
            if (paths.stream().noneMatch(path -> Path.of(exclude).startsWith(path))) {
                throw new IllegalArgumentException("Excluded path must be inside one of the service's paths: " + exclude);
            }
        }
        for (String path : paths) {
            if (excludes.stream().anyMatch(exclude -> Path.of(path).startsWith(exclude))) {
                throw new IllegalArgumentException("Path is inside an excluded path: " + path);
            }
        }
        return this;
    }

    private static List<String> normalize(List<String> values) {
        return values == null ? List.of() : values.stream()
            .filter(Objects::nonNull)
            .map(String::strip)
            .filter(value -> !value.isEmpty())
            .map(value -> value.startsWith("/") ? Path.of(value).normalize().toString() : value)
            .distinct()
            .toList();
    }

    private static void validateLocation(String label, String path) {
        if (path.length() > MAX_PATH_LENGTH) {
            throw new IllegalArgumentException(label + " is longer than " + MAX_PATH_LENGTH + " characters");
        }
        if (!path.startsWith("/")) {
            throw new IllegalArgumentException(label + " must be absolute: " + path);
        }
        if (path.equals("/")) {
            throw new IllegalArgumentException(label + " must not be the filesystem root");
        }
        if (path.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(label + " must not contain control characters: " + path);
        }
    }
}

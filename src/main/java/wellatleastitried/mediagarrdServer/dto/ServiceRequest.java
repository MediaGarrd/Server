package wellatleastitried.mediagarrdServer.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import wellatleastitried.mediagarrdServer.model.ServiceDefinition;
import wellatleastitried.mediagarrdServer.utilities.BraceExpansion;

public record ServiceRequest(String name, List<String> paths, List<String> excludes) {

    public boolean keepsExistingExcludes() {
        return excludes == null;
    }

    public ServiceDefinition toDefinition() {
        return new ServiceDefinition(name, expandAll(paths), expandAll(excludes));
    }

    private static List<String> expandAll(List<String> patterns) {
        List<String> expanded = new ArrayList<>();
        if (patterns == null) {
            return expanded;
        }
        for (String pattern : patterns.stream().filter(Objects::nonNull).map(String::strip).toList()) {
            if (pattern.length() > ServiceDefinition.MAX_PATH_LENGTH) {
                throw new IllegalArgumentException("Path is longer than " + ServiceDefinition.MAX_PATH_LENGTH + " characters");
            }
            expanded.addAll(BraceExpansion.expand(pattern, ServiceDefinition.MAX_PATHS));
            if (expanded.size() > ServiceDefinition.MAX_PATHS) {
                throw new IllegalArgumentException("A service has at most " + ServiceDefinition.MAX_PATHS + " paths and excluded paths each");
            }
        }
        return expanded;
    }
}

package com.netflix.gradle.plugins.deb;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Resolves the nearest symbolic-link ancestor while visiting one package's inputs. */
final class ParentSymlinkResolver {
    private final Map<File, Optional<File>> nearestSymlinkByDirectory = new HashMap<>();

    File findParent(File file) {
        var parent = file.getParentFile();
        if (parent == null) {
            return null;
        }
        var cached = nearestSymlinkByDirectory.get(parent);
        if (cached != null) {
            return cached.orElse(null);
        }
        var link = Files.isSymbolicLink(parent.toPath()) ? parent : findParent(parent);
        nearestSymlinkByDirectory.put(parent, Optional.ofNullable(link));
        return link;
    }
}

package com.netflix.gradle.plugins.deb;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/** Resolves the nearest symbolic-link ancestor while visiting one package's inputs. */
final class ParentSymlinkResolver {
    // Null values remember that an ancestor has no symbolic-link parent.
    private final Map<File, File> parents = new HashMap<>();

    File findParent(File file) {
        var parent = file.getParentFile();
        if (parent == null) {
            return null;
        }
        if (parents.containsKey(parent)) {
            return parents.get(parent);
        }
        var link = Files.isSymbolicLink(parent.toPath()) ? parent : findParent(parent);
        parents.put(parent, link);
        return link;
    }
}

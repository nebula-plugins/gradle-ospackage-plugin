package com.netflix.gradle.plugins.deb

import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Files
import java.nio.file.Path

class ParentSymlinkResolverSpec extends Specification {
    @TempDir
    Path directory

    def setup() {
        // Do not include host aliases such as macOS /var in the paths under test.
        directory = directory.toRealPath()
    }

    def 'ordinary siblings have no symbolic-link ancestor'() {
        given:
        def parent = Files.createDirectories(directory.resolve('ordinary/children'))
        def resolver = new ParentSymlinkResolver()

        expect:
        resolver.findParent(parent.resolve('first.txt').toFile()) == null
        resolver.findParent(parent.resolve('second.txt').toFile()) == null
    }

    def 'resolves a linked parent without canonicalizing the source path'() {
        given:
        def target = Files.createDirectories(directory.resolve('target/nested'))
        def link = Files.createSymbolicLink(directory.resolve('alias'), directory.resolve('target'))
        def resolver = new ParentSymlinkResolver()

        expect:
        resolver.findParent(link.resolve('nested/first.txt').toFile()) == link.toFile()
        resolver.findParent(link.resolve('nested/second.txt').toFile()) == link.toFile()
        resolver.findParent(target.resolve('regular.txt').toFile()) == null
    }

    def 'returns the nearest link when multiple ancestors are symbolic links'() {
        given:
        def target = Files.createDirectories(directory.resolve('target'))
        def innerTarget = Files.createDirectories(directory.resolve('inner-target'))
        Files.createSymbolicLink(target.resolve('near'), innerTarget)
        def outer = Files.createSymbolicLink(directory.resolve('outer'), target)
        def resolver = new ParentSymlinkResolver()

        expect:
        resolver.findParent(outer.resolve('ordinary.txt').toFile()) == outer.toFile()
        resolver.findParent(outer.resolve('near/file.txt').toFile()) == outer.resolve('near').toFile()
    }

    def 'does not treat the file itself as its parent link'() {
        given:
        def target = Files.writeString(directory.resolve('target.txt'), 'content')
        def link = Files.createSymbolicLink(directory.resolve('alias.txt'), target)

        expect:
        new ParentSymlinkResolver().findParent(link.toFile()) == null
    }
}

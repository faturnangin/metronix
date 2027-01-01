package org.metronix;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;

/** Puts a new Linux in the place of the old one. The old one waits in ROOT.old until the new one is whole, which ROOT/.complete says. No Android in here: tests/swap.sh runs it on a computer. */
class Swap {
    interface Say { void say(String s); }
    private static void run(String... c) throws IOException { try { new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(new File("/dev/null")).start().waitFor(); } catch (InterruptedException e) { throw new InterruptedIOException(); } }
    static void delete(File f) throws IOException {
        for (int i = 0; ; i++) { if (i > 0) run("chmod", "-R", "u+rwx", f.getPath()); run("rm", "-rf", f.getPath());      // nothing can be deleted in a folder without the right to write
            if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) return; if (i == 3) throw new IOException("cannot delete " + f); }
    }
    /** After a replacement, finished or cut off: keeps the one that is whole. */
    static void settle(File r) throws IOException {
        File old = new File(r + ".old"); if (!old.exists()) return;
        if (!new File(r, ".complete").exists()) {
            if (new File(old, "home/nixbox").exists()) { delete(r); move(old, r, "cannot restore Linux"); return; }
            if (!new File(r, "home/nixbox").exists()) throw new IOException("cannot find the home folder; nothing was deleted");
            writable(r); new File(r, ".complete").createNewFile();          // the home folder was moved, and then it was cut off
        }
        delete(old);
    }
    static void move(File a, File b, String what) throws IOException { try { Files.move(a.toPath(), b.toPath(), StandardCopyOption.ATOMIC_MOVE); } catch (IOException e) { throw new IOException(what + ": " + e, e); } }
    /** systemd makes the root folder read-only (0555), as on a PC. There, root may still write; an app may not, and could not take the home folder out. */
    private static void writable(File d) throws IOException { Set<PosixFilePermission> m = Files.getPosixFilePermissions(d.toPath()); if (m.add(PosixFilePermission.OWNER_WRITE)) Files.setPosixFilePermissions(d.toPath(), m); }
    /** Moves the home folder from the old system to the new one, or copies it where it cannot be moved. Either way the old system is whole until the new one is. */
    static void home(File old, File r, Say log) throws IOException {
        File from = new File(old, "home"), to = new File(r, "home"); if (!new File(from, "nixbox").exists()) throw new IOException("the old system has no home folder");
        IOException why = null;
        for (int i = 0; i < 3; i++) try { writable(old); writable(r); delete(to); Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE); return; } catch (IOException e) { why = e; log.say("moving the home folder: " + e); }
        try { delete(to); copy(from.toPath(), to.toPath()); } catch (IOException e) { e.addSuppressed(why); throw new IOException("cannot move the home folder (" + why + ") nor copy it (" + e + ")", e); }
    }
    private static void copy(Path from, Path to) throws IOException {
        long[] size = { 0 }; Map<Path, Set<PosixFilePermission>> rights = new HashMap<>(); Files.walkFileTree(from, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) throws IOException { rights.put(p, open(p, true)); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) { if (a.isRegularFile()) size[0] += a.size() + 4096; return FileVisitResult.CONTINUE; } });
        long free = to.toFile().getParentFile().getUsableSpace(); if (free < size[0] + 100_000_000L) throw new IOException("needs " + (size[0] / 1000_000 + 100) + " MB of free storage, and " + free / 1000_000 + " MB are free");
        Files.walkFileTree(from, new SimpleFileVisitor<Path>() {
            private Path at(Path p) { return to.resolve(from.relativize(p).toString()); }
            @Override public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) throws IOException { Files.createDirectory(at(p)); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) throws IOException {
                if (a.isOther()) return FileVisitResult.CONTINUE;          // sockets and pipes are made anew by their programs
                Set<PosixFilePermission> m = a.isSymbolicLink() ? null : open(p, false); Files.copy(p, at(p), LinkOption.NOFOLLOW_LINKS, StandardCopyOption.COPY_ATTRIBUTES); if (m != null) Files.setPosixFilePermissions(at(p), m); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path p, IOException e) throws IOException { if (e != null) throw e; Files.setLastModifiedTime(at(p), Files.getLastModifiedTime(p)); Files.setPosixFilePermissions(at(p), rights.getOrDefault(p, Files.getPosixFilePermissions(p))); return FileVisitResult.CONTINUE; } });
    }
    /** Makes a file or folder readable to ourselves where it is not; returns the rights it had. */
    private static Set<PosixFilePermission> open(Path p, boolean dir) throws IOException {
        Set<PosixFilePermission> m = Files.getPosixFilePermissions(p), n = EnumSet.copyOf(m.isEmpty() ? EnumSet.noneOf(PosixFilePermission.class) : m); n.add(PosixFilePermission.OWNER_READ); if (dir) n.add(PosixFilePermission.OWNER_EXECUTE);
        if (!n.equals(m)) Files.setPosixFilePermissions(p, n); return m;
    }
}

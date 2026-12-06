/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sejda.sambox.pdmodel.font;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The test fonts are synthetic, two glyphs each: cff2.otf has CFF2 outlines (no 'CFF ' table),
 * cff2-and-ttf.ttc is a collection with the same CFF2 font followed by a TrueType one.
 */
public class FileSystemFontProviderTest
{
    private static final String CFF2_FONT = "SamboxTestCFF2-Regular";
    private static final String TTF_FONT = "SamboxTestTTF-Regular";
    private static final String CACHED_FONT = "ReadFromTheCache";

    private CompletableFuture<Thread> saveThread = new CompletableFuture<>();

    @Test
    public void cff2FontIsIgnored() throws Exception
    {
        List<String> names = scan("cff2.otf");

        // still recorded, so that the file lands in the disk cache and is not scanned every time
        assertEquals(1, names.size());
        assertFalse(names.contains(CFF2_FONT));
    }

    @Test
    public void cff2FontDoesNotHideTheRestOfTheCollection() throws Exception
    {
        List<String> names = scan("cff2-and-ttf.ttc");

        assertEquals(2, names.size());
        assertFalse(names.contains(CFF2_FONT));
        assertTrue(names.contains(TTF_FONT));
    }

    @Test
    public void cacheIsSaved(@TempDir Path dir) throws Exception
    {
        var cache = dir.resolve(".sambox.cache");
        var fonts = provider("cff2-and-ttf.ttc", cache.toFile()).getFontInfo();
        awaitCacheSaved();

        assertEquals(fonts.size(), Files.readAllLines(cache).size());
    }

    /**
     * panose-high-bit.ttf is the TrueType test font with a panose weight of 0x85.
     */
    @Test
    public void panoseIsTheSameWhenReadFromTheCache(@TempDir Path dir) throws Exception
    {
        var cache = dir.resolve(".sambox.cache").toFile();
        var scanned = provider("panose-high-bit.ttf", cache).getFontInfo().getFirst().getPanose();
        awaitCacheSaved();
        var cached = provider("panose-high-bit.ttf", cache).getFontInfo().getFirst().getPanose();

        assertEquals(0x85, scanned.getWeight() & 0xFF);
        assertArrayEquals(scanned.getBytes(), cached.getBytes());
    }

    /**
     * FontMapperImpl scans the fonts on a virtual thread, which is a daemon thread. The thread
     * saving the cache must not inherit that, or the JVM could exit before the cache is saved.
     */
    @Test
    public void cacheIsSavedByNonDaemonThreadWhenCallerIsDaemon(@TempDir Path dir) throws Exception
    {
        var provider = provider("cff2-and-ttf.ttc", dir.resolve(".sambox.cache").toFile());
        Thread.ofVirtual().start(provider::getFontInfo).join();

        assertFalse(awaitCacheSaved().isDaemon());
    }

    @Test
    public void noTemporaryFileIsLeftAfterSave(@TempDir Path dir) throws Exception
    {
        var cache = dir.resolve(".sambox.cache");
        provider("cff2-and-ttf.ttc", cache.toFile()).getFontInfo();
        awaitCacheSaved();

        try (var files = Files.list(dir))
        {
            assertEquals(List.of(cache), files.toList());
        }
    }

    /**
     * The cache is written to a temporary file and moved in place: it must not keep the owner-only
     * permissions temporary files usually get.
     */
    @Test
    public void cacheHasTheSamePermissionsAsAnyNewFile(@TempDir Path dir) throws Exception
    {
        assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        var cache = dir.resolve(".sambox.cache");
        provider("cff2-and-ttf.ttc", cache.toFile()).getFontInfo();
        awaitCacheSaved();

        var newFile = Files.createFile(dir.resolve("new"));
        assertEquals(Files.getPosixFilePermissions(newFile), Files.getPosixFilePermissions(cache));
    }

    @Test
    public void temporaryFileIsDeletedWhenSaveFails(@TempDir Path dir) throws Exception
    {
        // a non-empty directory where the cache file should be, so the cache can't be moved in place
        var cache = Files.createDirectory(dir.resolve(".sambox.cache"));
        Files.createFile(cache.resolve("content"));

        assertEquals(2, provider("cff2-and-ttf.ttc", cache.toFile()).getFontInfo().size());
        awaitCacheSaved();

        try (var files = Files.list(dir))
        {
            assertEquals(List.of(cache), files.toList());
        }
    }

    @Test
    public void secondCallReturnsTheSameFonts(@TempDir Path dir) throws Exception
    {
        var provider = provider("cff2-and-ttf.ttc", dir.resolve(".sambox.cache").toFile());
        var first = List.copyOf(provider.getFontInfo());
        awaitCacheSaved();

        assertEquals(first, provider.getFontInfo());
    }

    @Test
    public void concurrentCallsGetEachFontOnce(@TempDir Path dir) throws Exception
    {
        var provider = provider("cff2-and-ttf.ttc", dir.resolve(".sambox.cache").toFile());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor())
        {
            var sizes = Stream.generate(() -> executor.submit(() -> provider.getFontInfo().size()))
                    .limit(8).toList();
            for (var size : sizes)
            {
                assertEquals(2, size.get());
            }
        }
        awaitCacheSaved();
    }

    /**
     * gcid.ttf is the TrueType test font with an Apple 'gcid' table for Adobe-Japan1. Its
     * supplement is 0x8106, so that both bytes and the sign of the first one matter.
     */
    @Test
    public void gcidSupplementIsRead(@TempDir Path dir) throws Exception
    {
        var fonts = provider("gcid.ttf", dir.resolve(".sambox.cache").toFile()).getFontInfo();
        awaitCacheSaved();

        assertEquals(0x8106, fonts.getFirst().getCIDSystemInfo().getSupplement());
    }

    /**
     * A file the parsers reject is still recorded, so that it lands in the disk cache and is not
     * scanned every time.
     */
    @Test
    public void unparseableFontsAreCached(@TempDir Path dir) throws Exception
    {
        var fonts = new ArrayList<File>();
        for (var name : List.of("broken.ttf", "broken.otf", "broken.ttc", "broken.pfb"))
        {
            fonts.add(Files.writeString(dir.resolve(name), "not a font").toFile());
        }
        var cache = dir.resolve(".sambox.cache");
        provider(fonts, cache.toFile()).getFontInfo();
        awaitCacheSaved();

        assertEquals(fonts.size(), Files.readAllLines(cache).size());
    }

    @Test
    public void unchangedFontIsReadFromTheCache(@TempDir Path dir) throws Exception
    {
        var font = testFont(dir);
        var cache = cacheOf(font, dir);

        assertEquals(List.of(CACHED_FONT), names(provider(List.of(font), cache)));
    }

    @Test
    public void fontWithADifferentModificationTimeIsScannedAgain(@TempDir Path dir) throws Exception
    {
        var font = testFont(dir);
        var cache = cacheOf(font, dir);
        font.setLastModified(font.lastModified() + 5000);

        assertEquals(List.of(TTF_FONT), names(provider(List.of(font), cache)));
        awaitCacheSaved();
    }

    /**
     * An unparseable file is replaced by a font that keeps its modification time.
     */
    @Test
    public void fontWithADifferentSizeIsScannedAgain(@TempDir Path dir) throws Exception
    {
        var font = Files.writeString(dir.resolve("font.ttf"), "not a font").toFile();
        var modified = font.lastModified();
        var cache = cacheOf(font, dir);
        Files.copy(testFont(dir).toPath(), font.toPath(), REPLACE_EXISTING);
        font.setLastModified(modified);

        assertEquals(List.of(TTF_FONT), names(provider(List.of(font), cache)));
        awaitCacheSaved();
    }

    /**
     * A cache written by a version that didn't record the modification time and the size.
     */
    @Test
    public void cacheWithoutModificationTimeAndSizeIsRebuilt(@TempDir Path dir) throws Exception
    {
        var font = testFont(dir);
        var cache = cacheOf(font, dir);
        var lines = Files.readString(cache.toPath()).replaceAll("(?m)(\\|\\d+){2}$", "");
        Files.writeString(cache.toPath(), lines);

        assertEquals(List.of(TTF_FONT), names(provider(List.of(font), cache)));
        awaitCacheSaved();
    }

    private List<String> scan(String fontResource) throws IOException, URISyntaxException
    {
        File cache = File.createTempFile("sambox", ".cache");
        cache.deleteOnExit();
        return names(provider(fontResource, cache));
    }

    private List<String> names(FileSystemFontProvider provider)
    {
        return provider.getFontInfo().stream().map(FontInfo::getPostScriptName)
                .collect(Collectors.toList());
    }

    /**
     * @return a copy of the TrueType test font, free to be modified
     */
    private File testFont(Path dir) throws IOException
    {
        try (var font = getClass().getResourceAsStream("panose-high-bit.ttf"))
        {
            var copy = dir.resolve("test-font.ttf");
            Files.copy(font, copy);
            return copy.toFile();
        }
    }

    /**
     * Scans the font and renames it in the saved cache, to tell a font read from the cache from a
     * scanned one.
     */
    private File cacheOf(File font, Path dir) throws Exception
    {
        var cache = dir.resolve(".sambox.cache");
        provider(List.of(font), cache.toFile()).getFontInfo();
        awaitCacheSaved();
        Files.writeString(cache, Files.readString(cache).replaceAll("(?m)^[^|]*", CACHED_FONT));
        return cache.toFile();
    }

    private FileSystemFontProvider provider(String fontResource, File cache)
            throws URISyntaxException
    {
        return provider(List.of(new File(getClass().getResource(fontResource).toURI())), cache);
    }

    private FileSystemFontProvider provider(List<File> fonts, File cache)
    {
        return new FileSystemFontProvider()
        {
            @Override
            protected List<File> findFontFiles()
            {
                return fonts;
            }

            @Override
            protected File getDiskCacheFile()
            {
                // the save asks for the cache file from its own thread
                if ("save-font-cache".equals(Thread.currentThread().getName()))
                {
                    saveThread.complete(Thread.currentThread());
                }
                return cache;
            }
        };
    }

    /**
     * @return the thread that saved the cache, once it has finished
     */
    private Thread awaitCacheSaved() throws Exception
    {
        var thread = saveThread.get(10, SECONDS);
        thread.join();
        saveThread = new CompletableFuture<>();
        return thread;
    }
}

/*
 * Copyright (C) 2026, João Dinis Ferreira <hello@joaof.eu> and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */

package org.eclipse.jgit.blame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import org.eclipse.jgit.junit.RepositoryTestCase;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class IgnoreRevsFileTest extends RepositoryTestCase {
	private static final String SHA1 = "0123456789012345678901234567890123456789";

	private static final String SHA2 = "abcdefabcdefabcdefabcdefabcdefabcdefabcd";

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void testFullObjectIds() throws Exception {
		Set<ObjectId> revs = parse(SHA1 + "\n" + SHA2 + "\n");
		assertEquals(2, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
		assertTrue(revs.contains(ObjectId.fromString(SHA2)));
	}

	@Test
	public void testCommentsAndBlankLines() throws Exception {
		Set<ObjectId> revs = parse("# a comment\n\n   \n" + SHA1
				+ "\n# another comment\n");
		assertEquals(1, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	@Test
	public void testTrailingComment() throws Exception {
		Set<ObjectId> revs = parse(SHA1 + " # bulk reformat\n");
		assertEquals(1, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	@Test
	public void testSurroundingWhitespaceTolerated() throws Exception {
		Set<ObjectId> revs = parse("  " + SHA1 + "  \r\n");
		assertEquals(1, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	@Test
	public void testEmptyFile() throws Exception {
		assertEquals(0, parse("").size());
	}

	@Test
	public void testAbbreviatedIdRejected() throws Exception {
		Path file = writeIgnoreFile(SHA1.substring(0, 12) + "\n");
		IgnoreRevsFileException e = assertThrows(IgnoreRevsFileException.class,
				() -> IgnoreRevsFile.parse(file));
		assertTrue(e.getMessage().contains("line 1"));
	}

	@Test
	public void testGarbageLineRejected() throws Exception {
		Path file = writeIgnoreFile(SHA1 + "\nnot-a-sha\n");
		IgnoreRevsFileException e = assertThrows(IgnoreRevsFileException.class,
				() -> IgnoreRevsFile.parse(file));
		assertTrue(e.getMessage().contains("line 2"));
		assertTrue(e.getMessage().contains("not-a-sha"));
	}

	@Test
	public void testMissingFile() {
		Path missing = tmp.getRoot().toPath().resolve("does-not-exist");
		assertThrows(IgnoreRevsFileException.class,
				() -> IgnoreRevsFile.parse(missing));
	}

	@Test
	public void testResolveConfiguredRelativePath() throws Exception {
		writeTrashFile("revs", SHA1 + "\n");
		setConfigured("revs");
		Set<ObjectId> revs = IgnoreRevsFile.resolve(db,
				Collections.emptyList());
		assertEquals(1, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	@Test
	public void testResolveConfiguredAbsolutePath() throws Exception {
		Path file = tmp.newFile("abs-revs").toPath();
		Files.writeString(file, SHA1 + "\n");
		setConfigured(file.toAbsolutePath().toString());
		Set<ObjectId> revs = IgnoreRevsFile.resolve(db,
				Collections.emptyList());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	@Test
	public void testResolveExtraFilesAfterConfigured() throws Exception {
		writeTrashFile("configured", SHA1 + "\n");
		writeTrashFile("extra", SHA2 + "\n");
		setConfigured("configured");
		Set<ObjectId> revs = IgnoreRevsFile.resolve(db,
				Collections.singletonList("extra"));
		assertEquals(2, revs.size());
	}

	@Test
	public void testResolveEmptyConfigValueClears() throws Exception {
		writeTrashFile("first", SHA1 + "\n");
		writeTrashFile("second", SHA2 + "\n");
		FileBasedConfig config = db.getConfig();
		config.setStringList(ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_IGNORE_REVS_FILE,
				Arrays.asList("first", "", "second"));
		config.save();
		Set<ObjectId> revs = IgnoreRevsFile.resolve(db,
				Collections.emptyList());
		// The empty value clears the revisions collected before it, per
		// git's documented semantics; git's own implementation currently
		// applies the clearing only to the command line option.
		assertEquals(1, revs.size());
		assertTrue(revs.contains(ObjectId.fromString(SHA2)));
	}

	@Test
	public void testResolveEmptyExtraFileClearsConfigured() throws Exception {
		writeTrashFile("configured", SHA1 + "\n");
		setConfigured("configured");
		Set<ObjectId> revs = IgnoreRevsFile.resolve(db,
				Collections.singletonList(""));
		assertEquals(0, revs.size());
	}

	@Test
	public void testResolveBareRepository() throws Exception {
		Repository bare = createBareRepository();
		// No configuration: nothing to ignore, no working tree access.
		assertEquals(0,
				IgnoreRevsFile.resolve(bare, Collections.emptyList()).size());

		// Relative names resolve against the repository directory.
		Files.writeString(
				bare.getDirectory().toPath().resolve("bare-revs"),
				SHA1 + "\n");
		FileBasedConfig config = ((FileBasedConfig) bare.getConfig());
		config.setString(ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_IGNORE_REVS_FILE, "bare-revs");
		config.save();
		Set<ObjectId> revs = IgnoreRevsFile.resolve(bare,
				Collections.emptyList());
		assertTrue(revs.contains(ObjectId.fromString(SHA1)));
	}

	private void setConfigured(String value) throws Exception {
		FileBasedConfig config = db.getConfig();
		config.setString(ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_IGNORE_REVS_FILE, value);
		config.save();
	}

	private Set<ObjectId> parse(String content) throws IOException {
		return IgnoreRevsFile.parse(writeIgnoreFile(content));
	}

	private Path writeIgnoreFile(String content) throws IOException {
		Path file = tmp.newFile("ignore-revs").toPath();
		Files.writeString(file, content);
		return file;
	}
}

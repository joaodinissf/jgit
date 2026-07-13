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
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Set;

import org.eclipse.jgit.lib.ObjectId;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class IgnoreRevsFileTest {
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
		Path file = write(SHA1.substring(0, 12) + "\n");
		IOException e = assertThrows(IOException.class,
				() -> IgnoreRevsFile.parse(file));
		assertTrue(e.getMessage().contains("line 1"));
	}

	@Test
	public void testGarbageLineRejected() throws Exception {
		Path file = write(SHA1 + "\nnot-a-sha\n");
		IOException e = assertThrows(IOException.class,
				() -> IgnoreRevsFile.parse(file));
		assertTrue(e.getMessage().contains("line 2"));
		assertTrue(e.getMessage().contains("not-a-sha"));
	}

	@Test
	public void testMissingFile() {
		Path missing = tmp.getRoot().toPath().resolve("does-not-exist");
		assertThrows(NoSuchFileException.class,
				() -> IgnoreRevsFile.parse(missing));
	}

	private Set<ObjectId> parse(String content) throws IOException {
		return IgnoreRevsFile.parse(write(content));
	}

	private Path write(String content) throws IOException {
		Path file = tmp.newFile("ignore-revs").toPath();
		Files.writeString(file, content);
		return file;
	}
}

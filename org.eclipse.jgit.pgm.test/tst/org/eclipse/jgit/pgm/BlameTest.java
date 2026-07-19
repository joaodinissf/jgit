/*
 * Copyright (C) 2019 Thomas Wolf <thomas.wolf@paranor.ch> and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */
package org.eclipse.jgit.pgm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.MergeResult;
import org.eclipse.jgit.lib.CLIRepositoryTestCase;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Test;

public class BlameTest extends CLIRepositoryTestCase {

	@Test
	public void testBlameNoHead() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile("inIndex.txt", "index");
			git.add().addFilepattern("inIndex.txt").call();
		}
		assertThrows("no such ref: HEAD", Die.class,
				() -> execute("git blame inIndex.txt"));
	}

	@Test
	public void testBlameCommitted() throws Exception {
		try (Git git = new Git(db)) {
			git.commit().setMessage("initial commit").call();
			writeTrashFile("committed.txt", "committed");
			git.add().addFilepattern("committed.txt").call();
			git.commit().setMessage("commit").call();
		}
		assertStringArrayEquals(
				"1ad3399c (GIT_COMMITTER_NAME 2009-08-15 20:12:58 -0330 1) committed",
				execute("git blame committed.txt"));
	}

	@Test
	public void testBlameStaged() throws Exception {
		try (Git git = new Git(db)) {
			git.commit().setMessage("initial commit").call();
			writeTrashFile("inIndex.txt", "index");
			git.add().addFilepattern("inIndex.txt").call();
		}
		assertStringArrayEquals(
				"00000000 (Not Committed Yet 2009-08-15 20:12:58 -0330 1) index",
				execute("git blame inIndex.txt"));
	}

	@Test
	public void testBlameUnstaged() throws Exception {
		try (Git git = new Git(db)) {
			git.commit().setMessage("initial commit").call();
		}
		writeTrashFile("onlyInWorkingTree.txt", "not in repo");
		assertThrows("no such path 'onlyInWorkingTree.txt' in HEAD", Die.class,
				() -> execute("git blame onlyInWorkingTree.txt"));
	}

	@Test
	public void testBlameNonExisting() throws Exception {
		try (Git git = new Git(db)) {
			git.commit().setMessage("initial commit").call();
		}
		assertThrows("no such path 'does_not_exist.txt' in HEAD", Die.class,
				() -> execute("git blame does_not_exist.txt"));
	}

	@Test
	public void testBlameNonExistingInSubdir() throws Exception {
		try (Git git = new Git(db)) {
			git.commit().setMessage("initial commit").call();
		}
		assertThrows("no such path 'sub/does_not_exist.txt' in HEAD", Die.class,
				() -> execute("git blame sub/does_not_exist.txt"));
	}

	@Test
	public void testBlameMergeConflict() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile("file", "Origin\n");
			git.add().addFilepattern("file").call();
			git.commit().setMessage("initial commit").call();
			git.checkout().setCreateBranch(true)
					.setName("side").call();
			writeTrashFile("file",
					"Conflicting change from side branch\n");
			git.add().addFilepattern("file").call();
			RevCommit side = git.commit().setMessage("side commit")
					.setCommitter(new PersonIdent("gitter", "")).call();
			git.checkout().setName(Constants.MASTER).call();
			writeTrashFile("file", "Change on master branch\n");
			git.add().addFilepattern("file").call();
			git.commit().setMessage("Commit conflict on master")
					.setCommitter(new PersonIdent("gitter", "")).call();
			MergeResult result = git.merge()
					.include("side", side).call();
			assertTrue("Expected conflict on 'file'",
					result.getConflicts().containsKey("file"));
		}
		String[] expected = {
				"00000000 (Not Committed Yet 2009-08-15 20:12:58 -0330 1) <<<<<<< HEAD",
				"0f5b671c (gitter            2009-08-15 20:12:58 -0330 2) Change on master branch",
				"00000000 (Not Committed Yet 2009-08-15 20:12:58 -0330 3) =======",
				"ae78cff6 (gitter            2009-08-15 20:12:58 -0330 4) Conflicting change from side branch",
				"00000000 (Not Committed Yet 2009-08-15 20:12:58 -0330 5) >>>>>>> side" };
		assertArrayOfLinesEquals(expected, execute("git blame file"));
	}

	@Test
	public void testBlameIgnoreRev() throws Exception {
		RevCommit create, reformat;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "content\n");
			git.add().addFilepattern("file.txt").call();
			create = git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "content reformatted\n");
			git.add().addFilepattern("file.txt").call();
			reformat = git.commit().setMessage("reformat").call();
		}
		assertStringArrayEquals(
				abbrev(reformat) + " 1) content reformatted",
				execute("git blame -s file.txt"));
		assertStringArrayEquals(boundary(create) + " 1) content reformatted",
				execute("git blame -s --ignore-rev " + reformat.name()
						+ " file.txt"));
	}

	@Test
	public void testBlameIgnoreRevsFile() throws Exception {
		RevCommit create, reformat;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "content\n");
			git.add().addFilepattern("file.txt").call();
			create = git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "content reformatted\n");
			git.add().addFilepattern("file.txt").call();
			reformat = git.commit().setMessage("reformat").call();
		}
		writeTrashFile("revs", "# reformats\n" + reformat.name() + "\n");
		assertStringArrayEquals(boundary(create) + " 1) content reformatted",
				execute("git blame -s --ignore-revs-file revs file.txt"));
	}

	@Test
	public void testBlameIgnoreRevRejectsRevSetSyntax() throws Exception {
		RevCommit reformat;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "content\n");
			git.add().addFilepattern("file.txt").call();
			git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "content reformatted\n");
			git.add().addFilepattern("file.txt").call();
			reformat = git.commit().setMessage("reformat").call();
		}
		// ^rev is rev-set syntax, not a single commit; C git rejects it.
		assertThrows(Die.class, () -> execute(
				"git blame -s --ignore-rev ^" + reformat.name()
						+ " file.txt"));
	}

	@Test
	public void testBlameIgnoreRevsFileInvalid() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "content\n");
			git.add().addFilepattern("file.txt").call();
			git.commit().setMessage("create").call();
		}
		writeTrashFile("revs", "not-a-sha\n");
		assertThrows(Die.class, () -> execute(
				"git blame -s --ignore-revs-file revs file.txt"));
	}

	@Test
	public void testBlameMarkIgnoredLinesKeepsColumnsFixed()
			throws Exception {
		RevCommit create, reformat;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "alpha content\n");
			git.add().addFilepattern("file.txt").call();
			create = git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "  alpha content\n");
			git.add().addFilepattern("file.txt").call();
			reformat = git.commit().setMessage("reformat").call();
		}

		String command = "git blame -s --abbrev=8 --ignore-rev " //$NON-NLS-1$
				+ reformat.name() + " file.txt"; //$NON-NLS-1$
		assertStringArrayEquals(
				"^" + create.name().substring(0, 8) //$NON-NLS-1$
						+ " 1)   alpha content", //$NON-NLS-1$
				execute(command));

		setMarkConfig(true, false);
		assertStringArrayEquals(
				"^?" + create.name().substring(0, 7) //$NON-NLS-1$
						+ " 1)   alpha content", //$NON-NLS-1$
				execute(command));
	}

	@Test
	public void testBlameMarkUnblamableLinesKeepsCommit()
			throws Exception {
		RevCommit rewrite;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "ab\n");
			git.add().addFilepattern("file.txt").call();
			git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "cd\n");
			git.add().addFilepattern("file.txt").call();
			rewrite = git.commit().setMessage("rewrite").call();
		}

		String command = "git blame -s --abbrev=8 --ignore-rev " //$NON-NLS-1$
				+ rewrite.name() + " file.txt"; //$NON-NLS-1$
		assertStringArrayEquals(rewrite.name().substring(0, 9) + " 1) cd", //$NON-NLS-1$
				execute(command));

		setMarkConfig(true, false);
		assertStringArrayEquals(rewrite.name().substring(0, 9) + " 1) cd", //$NON-NLS-1$
				execute(command));

		setMarkConfig(true, true);
		assertStringArrayEquals(
				"*" + rewrite.name().substring(0, 8) + " 1) cd", //$NON-NLS-1$ //$NON-NLS-2$
				execute(command));
		String porcelain = String.join("\n", //$NON-NLS-1$
				execute("git blame --line-porcelain --ignore-rev " //$NON-NLS-1$
						+ rewrite.name() + " file.txt")); //$NON-NLS-1$
		assertTrue(porcelain.contains("\nunblamable\n")); //$NON-NLS-1$
	}

	@Test
	public void testBlameLinePorcelainGatesIgnoredToken()
			throws Exception {
		RevCommit create, reformat;
		try (Git git = new Git(db)) {
			writeTrashFile("file.txt", "alpha content\n");
			git.add().addFilepattern("file.txt").call();
			create = git.commit().setMessage("create").call();
			writeTrashFile("file.txt", "  alpha content\n");
			git.add().addFilepattern("file.txt").call();
			reformat = git.commit().setMessage("reformat").call();
		}

		String command = "git blame --line-porcelain --ignore-rev " //$NON-NLS-1$
				+ reformat.name() + " file.txt"; //$NON-NLS-1$
		String unmarked = String.join("\n", execute(command)); //$NON-NLS-1$
		assertFalse(unmarked.contains("\nignored\n")); //$NON-NLS-1$
		assertTrue(unmarked.contains("\nprevious " + create.name() //$NON-NLS-1$
				+ " file.txt\n")); //$NON-NLS-1$
		assertTrue(unmarked.startsWith(create.name() + " 1 1 1\n")); //$NON-NLS-1$

		setMarkConfig(true, false);
		String marked = String.join("\n", execute(command)); //$NON-NLS-1$
		assertTrue(marked.contains("\nignored\n")); //$NON-NLS-1$
		assertTrue(marked.contains("\nboundary\n")); //$NON-NLS-1$
		assertTrue(marked.contains("\nprevious " + create.name() //$NON-NLS-1$
				+ " file.txt\n")); //$NON-NLS-1$
		assertTrue(marked.contains(
				"\nfilename file.txt\nignored\n\t  alpha content")); //$NON-NLS-1$
	}

	private void setMarkConfig(boolean ignored, boolean unblamable)
			throws Exception {
		StoredConfig config = db.getConfig();
		config.setBoolean(ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_MARK_IGNORED_LINES, ignored);
		config.setBoolean(ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_MARK_UNBLAMABLE_LINES, unblamable);
		config.save();
	}

	private String abbrev(RevCommit commit) {
		return commit.name().substring(0, 8);
	}

	private String boundary(RevCommit commit) {
		// Root commits are boundary commits: marked with '^' and
		// abbreviated one character shorter.
		return "^" + commit.name().substring(0, 7);
	}
}

/*
 * Copyright (C) 2011, GitHub Inc. and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */
package org.eclipse.jgit.api.blame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.blame.BlameGenerator;
import org.eclipse.jgit.blame.BlameResult;
import org.eclipse.jgit.blame.BlameResult.LineStatus;
import org.eclipse.jgit.junit.RepositoryTestCase;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.Test;

/** Unit tests of {@link BlameGenerator}. */
public class BlameGeneratorTest extends RepositoryTestCase {
	private static final String FILE = "file.txt";

	@Test
	public void testBoundLineDelete() throws Exception {
		try (Git git = new Git(db)) {
			String[] content1 = new String[] { "first", "second" };
			writeTrashFile(FILE, join(content1));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			String[] content2 = new String[] { "third", "first", "second" };
			writeTrashFile(FILE, join(content2));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("create file").call();

			try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
				generator.push(null, db.resolve(Constants.HEAD));
				assertEquals(3, generator.getResultContents().size());

				assertTrue(generator.next());
				assertEquals(c2, generator.getSourceCommit());
				assertEquals(1, generator.getRegionLength());
				assertEquals(0, generator.getResultStart());
				assertEquals(1, generator.getResultEnd());
				assertEquals(0, generator.getSourceStart());
				assertEquals(1, generator.getSourceEnd());
				assertEquals(FILE, generator.getSourcePath());

				assertTrue(generator.next());
				assertEquals(c1, generator.getSourceCommit());
				assertEquals(2, generator.getRegionLength());
				assertEquals(1, generator.getResultStart());
				assertEquals(3, generator.getResultEnd());
				assertEquals(0, generator.getSourceStart());
				assertEquals(2, generator.getSourceEnd());
				assertEquals(FILE, generator.getSourcePath());

				assertFalse(generator.next());
			}
		}
	}

	@Test
	public void testRenamedBoundLineDelete() throws Exception {
		try (Git git = new Git(db)) {
			final String FILENAME_1 = "subdir/file1.txt";
			final String FILENAME_2 = "subdir/file2.txt";

			String[] content1 = new String[] { "first", "second" };
			writeTrashFile(FILENAME_1, join(content1));
			git.add().addFilepattern(FILENAME_1).call();
			RevCommit c1 = git.commit().setMessage("create file1").call();

			// rename it
			writeTrashFile(FILENAME_2, join(content1));
			git.add().addFilepattern(FILENAME_2).call();
			deleteTrashFile(FILENAME_1);
			git.rm().addFilepattern(FILENAME_1).call();
			git.commit().setMessage("rename file1.txt to file2.txt").call();

			// and change the new file
			String[] content2 = new String[] { "third", "first", "second" };
			writeTrashFile(FILENAME_2, join(content2));
			git.add().addFilepattern(FILENAME_2).call();
			RevCommit c2 = git.commit().setMessage("change file2").call();

			try (BlameGenerator generator = new BlameGenerator(db,
					FILENAME_2)) {
				generator.push(null, db.resolve(Constants.HEAD));
				assertEquals(3, generator.getResultContents().size());

				assertTrue(generator.next());
				assertEquals(c2, generator.getSourceCommit());
				assertEquals(1, generator.getRegionLength());
				assertEquals(0, generator.getResultStart());
				assertEquals(1, generator.getResultEnd());
				assertEquals(0, generator.getSourceStart());
				assertEquals(1, generator.getSourceEnd());
				assertEquals(FILENAME_2, generator.getSourcePath());

				assertTrue(generator.next());
				assertEquals(c1, generator.getSourceCommit());
				assertEquals(2, generator.getRegionLength());
				assertEquals(1, generator.getResultStart());
				assertEquals(3, generator.getResultEnd());
				assertEquals(0, generator.getSourceStart());
				assertEquals(2, generator.getSourceEnd());
				assertEquals(FILENAME_1, generator.getSourcePath());

				assertFalse(generator.next());
			}

			// and test again with other BlameGenerator API:
			try (BlameGenerator generator = new BlameGenerator(db,
					FILENAME_2)) {
				generator.push(null, db.resolve(Constants.HEAD));
				BlameResult result = generator.computeBlameResult();

				assertEquals(3, result.getResultContents().size());

				assertEquals(c2, result.getSourceCommit(0));
				assertEquals(FILENAME_2, result.getSourcePath(0));

				assertEquals(c1, result.getSourceCommit(1));
				assertEquals(FILENAME_1, result.getSourcePath(1));

				assertEquals(c1, result.getSourceCommit(2));
				assertEquals(FILENAME_1, result.getSourcePath(2));
			}
		}
	}

	@Test
	public void testLinesAllDeletedShortenedWalk() throws Exception {
		try (Git git = new Git(db)) {
			String[] content1 = new String[] { "first", "second", "third" };

			writeTrashFile(FILE, join(content1));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("create file").call();

			String[] content2 = new String[] { "" };

			writeTrashFile(FILE, join(content2));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join(content1));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("create file").call();

			try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
				generator.push(null, db.resolve(Constants.HEAD));
				assertEquals(3, generator.getResultContents().size());

				assertTrue(generator.next());
				assertEquals(c3, generator.getSourceCommit());
				assertEquals(0, generator.getResultStart());
				assertEquals(3, generator.getResultEnd());

				assertFalse(generator.next());
			}
		}
	}

	@Test
	public void testIgnoreReformatCommit() throws Exception {
		try (Git git = new Git(db)) {
			String[] content1 = new String[] { "first", "second", "third" };
			writeTrashFile(FILE, join(content1));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			String[] content2 = new String[] { "  first", "  second",
					"  third" };
			writeTrashFile(FILE, join(content2));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("reformat").call();

			// Without ignoring, the reformat commit is blamed for all lines.
			try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
				generator.push(null, db.resolve(Constants.HEAD));
				assertTrue(generator.next());
				assertEquals(c2, generator.getSourceCommit());
				assertEquals(3, generator.getRegionLength());
				assertFalse(generator.next());
			}

			// Ignoring the reformat blames its parent for all lines.
			try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
				generator.setIgnoreRevs(Collections.singleton(c2));
				generator.push(null, db.resolve(Constants.HEAD));
				assertTrue(generator.next());
				assertEquals(c1, generator.getSourceCommit());
				assertEquals(3, generator.getRegionLength());
				assertEquals(0, generator.getResultStart());
				assertEquals(3, generator.getResultEnd());
				assertEquals(0, generator.getSourceStart());
				assertEquals(3, generator.getSourceEnd());
				assertEquals(LineStatus.IGNORED,
						generator.getLineStatus());
				assertEquals(c1, generator.getPreviousCommit());
				assertEquals(FILE, generator.getPreviousPath());
				assertFalse(generator.next());
			}
		}
	}

	@Test
	public void testIgnoredCommitKeepsBlameForInsertedLines()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("first", "second"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("first", "middle", "second"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("insert line").call();

			BlameResult lines = blame(Collections.singleton(c2));
			// The parent never contained the inserted line; it stays
			// blamed on the ignored commit.
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(c2, lines.getSourceCommit(1));
			assertEquals(LineStatus.UNBLAMABLE, lines.getLineStatus(1));
			assertEquals(c1, lines.getSourceCommit(2));
		}
	}

	@Test
	public void testIgnoredCommitLineShift() throws Exception {
		// Each changed line is matched independently by content. The first two
		// lines share bigrams with their expected parent lines; the disjoint
		// insertion has no acceptable match.
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("alpha", "beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("alpha2", "beta2", "gamma"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("rewrite region").call();

			BlameResult lines = blame(Collections.singleton(c2));
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(c1, lines.getSourceCommit(1));
			assertEquals(c2, lines.getSourceCommit(2));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(1));
			assertEquals(LineStatus.UNBLAMABLE, lines.getLineStatus(2));
		}
	}

	@Test
	public void testIgnoreConsecutiveCommits() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("content"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("  content"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("first rewrite").call();

			writeTrashFile(FILE, join("\tcontent"));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("second rewrite").call();

			Set<RevCommit> ignored = new HashSet<>();
			ignored.add(c2);
			ignored.add(c3);
			BlameResult lines = blame(ignored);
			// Blame cascades through both ignored commits to the first
			// non-ignored ancestor.
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
		}
	}

	@Test
	public void testIgnoredRootCommitIsStillBlamed() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("first"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			BlameResult lines = blame(Collections.singleton(c1));
			// There is no earlier revision to pass blame to.
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(LineStatus.NORMAL, lines.getLineStatus(0));
		}
	}

	@Test
	public void testIgnoredMergeKeepsBlameForMergeOnlyLines()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("base"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("side", "base"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("side change").call();

			git.checkout().setName("master").call();
			writeTrashFile(FILE, join("base", "main"));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("main change").call();

			git.merge().include(c2).setCommit(false).call();
			// Resolve with content containing a line from each side plus
			// a line that exists in neither parent.
			writeTrashFile(FILE, join("side", "base", "main", "merged"));
			git.add().addFilepattern(FILE).call();
			RevCommit m = git.commit().setMessage("merge").call();
			assertEquals(2, m.getParentCount());

			BlameResult lines = blame(Collections.singleton(m));
			assertEquals(c2, lines.getSourceCommit(0));
			assertEquals(LineStatus.NORMAL, lines.getLineStatus(0));
			assertEquals(c1, lines.getSourceCommit(1));
			assertEquals(LineStatus.NORMAL, lines.getLineStatus(1));
			assertEquals(c3, lines.getSourceCommit(2));
			assertEquals(LineStatus.NORMAL, lines.getLineStatus(2));
			// The merge-only line exists in neither parent and stays
			// blamed on the ignored merge.
			assertEquals(m, lines.getSourceCommit(3));
		}
	}

	@Test
	public void testIgnoredCommitWithRename() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("a", "b", "c", "d", "e"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			// Rename and modify one line in the same, ignored commit.
			writeTrashFile("renamed.txt", join("a", "b2", "c", "d", "e"));
			deleteTrashFile(FILE);
			git.add().addFilepattern(".").setUpdate(false).call();
			git.rm().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("rename and modify")
					.call();

			try (BlameGenerator generator = new BlameGenerator(db,
					"renamed.txt")) {
				generator.setIgnoreRevs(Collections.singleton(c2));
				generator.push(null, db.resolve(Constants.HEAD));
				BlameResult lines = BlameResult.create(generator);
				lines.computeAll();
				for (int i = 0; i < 5; i++) {
					if (i == 1) {
						assertEquals(c2, lines.getSourceCommit(i));
						assertEquals(LineStatus.UNBLAMABLE,
								lines.getLineStatus(i));
					} else {
						assertEquals(c1, lines.getSourceCommit(i));
						assertEquals(FILE, lines.getSourcePath(i));
					}
				}
			}
		}
	}

	@Test
	public void testIgnoredCommitMatchesCrossedLinesIndependently()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE,
					join("left alpha content", "right beta content"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE,
					join("RIGHT BETA CONTENT!", "LEFT ALPHA CONTENT!"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("swap and reformat").call();

			BlameResult lines = blame(Collections.singleton(c2));
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(1, lines.getSourceLine(0));
			assertEquals(c1, lines.getSourceCommit(1));
			assertEquals(0, lines.getSourceLine(1));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(1));
		}
	}

	@Test
	public void testIgnoredStatusSurvivesOrdinaryBlameWalk()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("alpha content"));
			git.add().addFilepattern(FILE).call();
			RevCommit origin = git.commit().setMessage("create file").call();

			writeTrashFile("other.txt", "other\n");
			git.add().addFilepattern("other.txt").call();
			RevCommit parent = git.commit().setMessage("unrelated").call();

			writeTrashFile(FILE, join("  alpha content"));
			git.add().addFilepattern(FILE).call();
			RevCommit ignored = git.commit().setMessage("reformat").call();

			BlameResult lines = blame(Collections.singleton(ignored));
			assertEquals(origin, lines.getSourceCommit(0));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
			assertEquals(parent, lines.getPreviousCommit(0));
			assertEquals(FILE, lines.getPreviousPath(0));
		}
	}

	@Test
	public void testReverseBlameHonorsIgnoreRevs() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("alpha", "beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("  alpha", "  beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("reformat").call();

			writeTrashFile(FILE, join("    alpha", "    beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("reformat again").call();

			BlameResult plain = reverseBlame(c1, c3, null);
			BlameResult ignoring = reverseBlame(c1, c3,
					Collections.singleton(c2));
			for (int i = 0; i < 2; i++) {
				assertEquals(c2, plain.getSourceCommit(i));
				assertEquals(c3, ignoring.getSourceCommit(i));
				assertEquals(LineStatus.IGNORED,
						ignoring.getLineStatus(i));
			}
		}
	}

	@Test
	public void testReverseBlameStopsAtUnblamableIgnoredRevision()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("ab"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("cd"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("disjoint rewrite").call();

			writeTrashFile(FILE, join("ef"));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("rewrite again").call();

			BlameResult lines = reverseBlame(c1, c3,
					Collections.singleton(c2));
			assertEquals(c2, lines.getSourceCommit(0));
			assertEquals(LineStatus.UNBLAMABLE, lines.getLineStatus(0));
		}
	}

	@Test
	public void testReverseBlameHonorsIgnoredRevisionAcrossFork()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("alpha content"));
			git.add().addFilepattern(FILE).call();
			RevCommit base = git.commit().setMessage("create file").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("  alpha content"));
			git.add().addFilepattern(FILE).call();
			RevCommit ignored = git.commit().setMessage("reformat").call();
			writeTrashFile(FILE, join("    alpha content"));
			git.add().addFilepattern(FILE).call();
			RevCommit sideTip = git.commit().setMessage("reformat again").call();

			git.checkout().setName(Constants.MASTER).call();
			writeTrashFile("other.txt", "other\n");
			git.add().addFilepattern("other.txt").call();
			RevCommit mainTip = git.commit().setMessage("unrelated").call();

			try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
				generator.setIgnoreRevs(Collections.singleton(ignored));
				generator.reverse(base, List.of(sideTip, mainTip));
				BlameResult lines = BlameResult.create(generator);
				lines.computeAll();
				assertEquals(sideTip, lines.getSourceCommit(0));
				assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
			}
		}
	}

	private BlameResult reverseBlame(RevCommit start, RevCommit end,
			Set<? extends ObjectId> ignoreRevs) throws Exception {
		try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
			if (ignoreRevs != null) {
				generator.setIgnoreRevs(ignoreRevs);
			}
			generator.reverse(start, end);
			BlameResult lines = BlameResult.create(generator);
			lines.computeAll();
			return lines;
		}
	}

	@Test
	public void testIgnoredMergeRewritingSharedLine() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("hello", "base"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("hello", "base", "side"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("side adds line").call();

			git.checkout().setName("master").call();
			writeTrashFile(FILE, join("hello", "base", "main"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("main adds line").call();

			git.merge().include(c2).setCommit(false).call();
			// Resolve the conflict and ALSO reformat the shared first
			// line: the merge modifies a line that exists in both
			// parents.
			writeTrashFile(FILE, join("HELLO", "base", "main", "side"));
			git.add().addFilepattern(FILE).call();
			RevCommit m = git.commit().setMessage("merge reformats hello")
					.call();
			assertEquals(2, m.getParentCount());

			// Without ignoring, the merge is blamed for the line it
			// rewrote.
			BlameResult plain = blame(Collections.emptySet());
			assertEquals(m, plain.getSourceCommit(0));

			// Ignoring the merge passes blame for the rewritten line to
			// a parent line, like C git; here both parents inherited the
			// line from c1.
			BlameResult ignoring = blame(Collections.singleton(m));
			assertEquals(c1, ignoring.getSourceCommit(0));
		}
	}

	@Test
	public void testIgnoredCommitSparseRegionStaysOnChild() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("old", "end"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("new-first", "new-second", "end"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("rewrite one to two")
					.call();

			writeTrashFile(FILE, join("new-second", "end"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("delete first").call();

			// Only the second rewritten line survives. It shares "nd" with the
			// nearby parent line "end", so content similarity wins over its
			// position in the edit.
			BlameResult lines = blame(Collections.singleton(c2));
			assertEquals(c1, lines.getSourceCommit(0));
			assertEquals(1, lines.getSourceLine(0));
			assertEquals(LineStatus.IGNORED, lines.getLineStatus(0));
			assertEquals(c1, lines.getSourceCommit(1));
		}
	}

	@Test
	public void testIgnoredMergeRewritesLineFromOneParent() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("base"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("create file").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("base", "side-line"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("side adds line").call();

			git.checkout().setName("master").call();
			writeTrashFile("other.txt", "unrelated\n");
			git.add().addFilepattern("other.txt").call();
			git.commit().setMessage("unrelated change on master").call();

			git.merge().include(c2).setCommit(false).call();
			// The merge rewrites the line only the side parent has.
			writeTrashFile(FILE, join("base", "SIDE-LINE"));
			git.add().addFilepattern(FILE).call();
			RevCommit m = git.commit().setMessage("merge rewrites side line")
					.call();
			assertEquals(2, m.getParentCount());

			BlameResult plain = blame(Collections.emptySet());
			assertEquals(m, plain.getSourceCommit(1));

			// Ignoring the merge passes the rewritten line to the one
			// parent that contained it.
			BlameResult ignoring = blame(Collections.singleton(m));
			assertEquals(c2, ignoring.getSourceCommit(1));
		}
	}

	@Test
	public void testIgnoredMergeDoesNotStealOtherParentsLines()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("a", "buf1", "b", "buf2", "c"));
			git.add().addFilepattern(FILE).call();
			RevCommit c0 = git.commit().setMessage("base").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("a", "buf1", "B1", "buf2", "c"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("side modifies line 3").call();

			git.checkout().setName("master").call();
			writeTrashFile(FILE, join("a", "buf1", "b", "buf2", "C2"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("main modifies line 5")
					.call();

			git.merge().include(db.resolve("side")).setCommit(false).call();
			// Rewrite line 3 to a value matching neither parent; keep
			// main's line 5 untouched.
			writeTrashFile(FILE, join("a", "buf1", "MERGED3", "buf2", "C2"));
			git.add().addFilepattern(FILE).call();
			RevCommit m = git.commit().setMessage("merge rewrites line 3")
					.call();
			assertEquals(2, m.getParentCount());

			BlameResult lines = blame(Collections.singleton(m));
			// Line 5 was modified by main only; the merge left it alone,
			// so ignoring the merge must not steal it from main.
			assertEquals(c2, lines.getSourceCommit(4));
			// The merge-only rewrite has no similar line in either parent.
			assertEquals(m, lines.getSourceCommit(2));
			assertEquals(LineStatus.UNBLAMABLE, lines.getLineStatus(2));
			assertEquals(c0, lines.getSourceCommit(0));
			assertEquals(c0, lines.getSourceCommit(1));
			assertEquals(c0, lines.getSourceCommit(3));
		}
	}

	@Test
	public void testIgnoredMergePrefersLaterParentsExactMatch()
			throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("a", "keep"));
			git.add().addFilepattern(FILE).call();
			RevCommit base = git.commit().setMessage("base").call();

			git.checkout().setCreateBranch(true).setName("side").call();
			writeTrashFile(FILE, join("a", "keep", "side-line"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("side keeps the line").call();

			git.checkout().setName("master").call();
			writeTrashFile(FILE, join("a", "REWRITTEN"));
			git.add().addFilepattern(FILE).call();
			git.commit().setMessage("main rewrites the line").call();

			git.merge().include(db.resolve("side")).setCommit(false).call();
			// The merge takes the side's version of the line; the first
			// parent's diff would cover it positionally.
			writeTrashFile(FILE, join("a", "keep", "side-line2"));
			git.add().addFilepattern(FILE).call();
			RevCommit m = git.commit().setMessage("merge keeps side line")
					.call();
			assertEquals(2, m.getParentCount());

			// The second parent holds the line as exact context; ignoring
			// the merge must not let the first parent's diff claim it
			// positionally onto its rewritten line.
			BlameResult lines = blame(Collections.singleton(m));
			assertEquals(base, lines.getSourceCommit(1));
		}
	}

	private BlameResult blame(Set<? extends ObjectId> ignoreRevs)
			throws Exception {
		try (BlameGenerator generator = new BlameGenerator(db, FILE)) {
			generator.setIgnoreRevs(ignoreRevs);
			generator.push(null, db.resolve(Constants.HEAD));
			BlameResult lines = BlameResult.create(generator);
			lines.computeAll();
			return lines;
		}
	}

	private static String join(String... lines) {
		StringBuilder joined = new StringBuilder();
		for (String line : lines)
			joined.append(line).append('\n');
		return joined.toString();
	}
}

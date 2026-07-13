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
import java.util.Set;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.blame.BlameGenerator;
import org.eclipse.jgit.blame.BlameResult;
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
			assertEquals(c1, lines.getSourceCommit(2));
		}
	}

	@Test
	public void testIgnoredCommitLineShift() throws Exception {
		// Documents the exact-diff limitation of ignore-revs: lines are
		// matched positionally inside each changed region, without the
		// fuzzy matching C git applies. Here the ignored commit rewrites
		// a 2-line region into 3 lines: the first two result lines map
		// positionally onto the parent's lines, the third has no parent
		// line and stays blamed on the ignored commit. A fuzzy matcher
		// (planned follow-up) could map differently.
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
		}
	}

	@Test
	public void testIgnoreConsecutiveCommits() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("one"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("two"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("first rewrite").call();

			writeTrashFile(FILE, join("three"));
			git.add().addFilepattern(FILE).call();
			RevCommit c3 = git.commit().setMessage("second rewrite").call();

			Set<RevCommit> ignored = new HashSet<>();
			ignored.add(c2);
			ignored.add(c3);
			BlameResult lines = blame(ignored);
			// Blame cascades through both ignored commits to the first
			// non-ignored ancestor.
			assertEquals(c1, lines.getSourceCommit(0));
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
			assertEquals(c1, lines.getSourceCommit(1));
			assertEquals(c3, lines.getSourceCommit(2));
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
					assertEquals(c1, lines.getSourceCommit(i));
					assertEquals(FILE, lines.getSourcePath(i));
				}
			}
		}
	}

	@Test
	public void testReverseBlameUnaffectedByIgnoreRevs() throws Exception {
		try (Git git = new Git(db)) {
			writeTrashFile(FILE, join("alpha", "beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c1 = git.commit().setMessage("create file").call();

			writeTrashFile(FILE, join("  alpha", "  beta"));
			git.add().addFilepattern(FILE).call();
			RevCommit c2 = git.commit().setMessage("reformat").call();

			// Ignoring has no effect on reverse blame, matching C git.
			BlameResult plain = reverseBlame(c1, c2, null);
			BlameResult ignoring = reverseBlame(c1, c2,
					Collections.singleton(c2));
			for (int i = 0; i < 2; i++) {
				assertEquals(plain.getSourceCommit(i),
						ignoring.getSourceCommit(i));
				assertEquals(plain.getSourceLine(i),
						ignoring.getSourceLine(i));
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

			// Only the second of the two rewritten lines survives. Its
			// position within the ignored commit's edit is past the
			// parent's side of the edit, so it has no positional
			// counterpart and must stay blamed on the ignored commit,
			// not be mapped onto a parent line it never matched.
			BlameResult lines = blame(Collections.singleton(c2));
			assertEquals(c2, lines.getSourceCommit(0));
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
			// Line 3 maps positionally onto the first parent's unmodified
			// line and continues to the base. (C git instead keeps it on
			// the merge: its fingerprint heuristic finds the contents too
			// dissimilar; without fingerprints the positional mapping is
			// this implementation's documented behavior.)
			assertEquals(c0, lines.getSourceCommit(2));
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

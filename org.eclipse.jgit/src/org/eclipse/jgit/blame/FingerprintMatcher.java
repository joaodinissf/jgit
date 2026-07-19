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

import java.nio.ByteBuffer;
import java.util.Arrays;

import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.diff.EditList;
import org.eclipse.jgit.diff.RawText;

/** Matches changed lines to similar lines in another version of a file. */
final class FingerprintMatcher {
	static final int EDIT_MINIMUM_SCORE = 0;

	static final int POSITIVE_EDIT_MINIMUM_SCORE = 1;

	static final int FILE_MINIMUM_SCORE = 9;

	static final int COMPETING_FILE_MINIMUM_SCORE = 10;

	private final Fingerprint[] candidates;

	private final boolean[] editedCandidates;

	private final boolean hasEditedCandidates;

	private final int editMinimumScore;

	FingerprintMatcher(RawText candidateText, EditList edits) {
		this(candidateText, edits, EDIT_MINIMUM_SCORE);
	}

	FingerprintMatcher(RawText candidateText, EditList edits,
			int editMinimumScore) {
		candidates = new Fingerprint[candidateText.size()];
		editedCandidates = new boolean[candidates.length];
		this.editMinimumScore = editMinimumScore;
		boolean hasEdited = false;
		for (int line = 0; line < candidates.length; line++) {
			candidates[line] = fingerprint(candidateText, line);
		}
		for (Edit edit : edits) {
			Arrays.fill(editedCandidates, edit.getBeginA(), edit.getEndA(),
					true);
			hasEdited |= edit.getLengthA() > 0;
		}
		hasEditedCandidates = hasEdited;
	}

	/**
	 * Find the most similar candidate line.
	 *
	 * @param changedText
	 *            text containing the changed line.
	 * @param changedLine
	 *            line to match.
	 * @param edit
	 *            edit containing the changed line.
	 * @return zero-based candidate line, or {@code -1} if none is acceptable.
	 */
	int findMatch(RawText changedText, int changedLine, Edit edit) {
		return findMatches(changedText, new int[] { changedLine },
				new Edit[] { edit })[0];
	}

	/**
	 * Match a batch of changed lines, assigning edited candidates to the
	 * strongest line claims before routing individual lines.
	 *
	 * @param changedText
	 *            text containing the changed lines.
	 * @param changedLines
	 *            zero-based lines to match.
	 * @param edits
	 *            edit containing each corresponding changed line.
	 * @return matched zero-based candidate lines; unmatched entries are
	 *         {@code -1}.
	 */
	int[] findMatches(RawText changedText, int[] changedLines, Edit[] edits) {
		if (changedLines.length != edits.length) {
			throw new IllegalArgumentException();
		}
		int[] result = new int[changedLines.length];
		Arrays.fill(result, -1);
		if (candidates.length == 0) {
			return result;
		}

		Fingerprint[] changed = new Fingerprint[changedLines.length];
		int[] expected = new int[changedLines.length];
		for (int line = 0; line < changedLines.length; line++) {
			changed[line] = fingerprint(changedText, changedLines[line]);
			expected[line] = expectedPosition(edits[line], changedLines[line]);
		}

		int[] assigned = assignEditedCandidates(changed, changedLines,
				expected);
		for (int changedLine = 0; changedLine < changed.length;
				changedLine++) {
			int candidate = assigned[changedLine];
			if (candidate >= 0) {
				int score = changed[changedLine]
						.similarity(candidates[candidate]);
				boolean inEdit = edits[changedLine].getBeginA() <= candidate
						&& candidate < edits[changedLine].getEndA();
				if (score >= (inEdit ? editMinimumScore
						: FILE_MINIMUM_SCORE)) {
					result[changedLine] = candidate;
					continue;
				}
			}

			Match unchanged = bestUnchangedMatch(changed[changedLine],
					expected[changedLine]);
			// Falling through an edited pool requires one additional shared
			// bigram before an untouched line is considered certain.
			int minimumScore = hasEditedCandidates
					? COMPETING_FILE_MINIMUM_SCORE
					: FILE_MINIMUM_SCORE;
			if (unchanged.score >= minimumScore) {
				result[changedLine] = unchanged.line;
			}
		}
		return result;
	}

	private int[] assignEditedCandidates(Fingerprint[] changed,
			int[] changedLines, int[] expected) {
		// Process the clearest child lines first. Each then takes its best
		// remaining edited candidate, making the assignment one-to-one.
		Integer[] order = new Integer[changed.length];
		int[] priorityScore = new int[changed.length];
		int[] priorityDistance = new int[changed.length];
		for (int line = 0; line < changed.length; line++) {
			order[line] = Integer.valueOf(line);
			Match priority = bestEditedMatch(changed[line], expected[line],
					null);
			priorityScore[line] = priority.score;
			priorityDistance[line] = priority.line < 0 ? Integer.MAX_VALUE
					: Math.abs(priority.line - expected[line]);
		}
		Arrays.sort(order, (left, right) -> {
			int result = Integer.compare(priorityScore[right.intValue()],
					priorityScore[left.intValue()]);
			if (result == 0) {
				result = Integer.compare(priorityDistance[left.intValue()],
						priorityDistance[right.intValue()]);
			}
			if (result == 0) {
				result = Integer.compare(changedLines[right.intValue()],
						changedLines[left.intValue()]);
			}
			return result;
		});

		boolean[] candidateAssigned = new boolean[candidates.length];
		int[] assigned = new int[changed.length];
		Arrays.fill(assigned, -1);
		for (Integer line : order) {
			Match match = bestEditedMatch(changed[line.intValue()],
					expected[line.intValue()], candidateAssigned);
			if (match.line >= 0) {
				candidateAssigned[match.line] = true;
				assigned[line.intValue()] = match.line;
			}
		}
		return assigned;
	}

	private Match bestEditedMatch(Fingerprint changed, int expected,
			boolean[] assigned) {
		int bestLine = -1;
		int bestScore = -1;
		int bestDistance = Integer.MAX_VALUE;
		for (int line = 0; line < candidates.length; line++) {
			if (!editedCandidates[line]
					|| (assigned != null && assigned[line])) {
				continue;
			}
			int score = changed.similarity(candidates[line]);
			int distance = Math.abs(line - expected);
			if (score > bestScore || (score == bestScore
					&& distance <= bestDistance)) {
				bestLine = line;
				bestScore = score;
				bestDistance = distance;
			}
		}
		return new Match(bestLine, bestScore);
	}

	private Match bestUnchangedMatch(Fingerprint changed, int expected) {
		int bestLine = -1;
		int bestScore = -1;
		int bestDistance = Integer.MAX_VALUE;
		for (int line = 0; line < candidates.length; line++) {
			if (editedCandidates[line]) {
				continue;
			}
			int score = changed.similarity(candidates[line]);
			int distance = Math.abs(line - expected);
			if (score > bestScore || (score == bestScore
					&& distance <= bestDistance)) {
				bestLine = line;
				bestScore = score;
				bestDistance = distance;
			}
		}
		return new Match(bestLine, bestScore);
	}

	/**
	 * Map a changed line proportionally from the changed side of an edit to
	 * the candidate side. Equal-length edits map line-for-line.
	 *
	 * @param edit
	 *            edit containing the changed line.
	 * @param changedLine
	 *            zero-based line on the B side of the edit.
	 * @return expected zero-based position on the A side.
	 */
	static int expectedPosition(Edit edit, int changedLine) {
		int changedLength = edit.getLengthB();
		if (changedLength == 0) {
			return edit.getBeginA();
		}
		int offset = changedLine - edit.getBeginB();
		long scaled = (long) offset * edit.getLengthA();
		return edit.getBeginA()
				+ (int) Math.round((double) scaled / changedLength);
	}

	static int similarity(RawText a, int aLine, RawText b, int bLine) {
		return fingerprint(a, aLine).similarity(fingerprint(b, bLine));
	}

	private static final class Match {
		final int line;

		final int score;

		Match(int line, int score) {
			this.line = line;
			this.score = score;
		}
	}

	private static Fingerprint fingerprint(RawText text, int line) {
		ByteBuffer raw = text.getRawString(line);
		int[] pairs = new int[Math.max(0, raw.remaining() - 1)];
		int pairCount = 0;
		int previous = -1;
		boolean inWhitespace = false;

		while (raw.hasRemaining()) {
			int current = raw.get() & 0xff;
			if (isWhitespace(current)) {
				if (inWhitespace) {
					continue;
				}
				current = ' ';
				inWhitespace = true;
			} else {
				inWhitespace = false;
				if ('A' <= current && current <= 'Z') {
					current += 'a' - 'A';
				}
			}

			if (previous >= 0) {
				pairs[pairCount++] = previous << 8 | current;
			}
			previous = current;
		}

		if (pairCount != pairs.length) {
			pairs = Arrays.copyOf(pairs, pairCount);
		}
		Arrays.sort(pairs);
		return new Fingerprint(pairs);
	}

	private static boolean isWhitespace(int b) {
		return b == ' ' || '\t' <= b && b <= '\r';
	}

	private static final class Fingerprint {
		private final int[] pairs;

		Fingerprint(int[] pairs) {
			this.pairs = pairs;
		}

		int similarity(Fingerprint other) {
			int common = 0;
			int a = 0;
			int b = 0;
			while (a < pairs.length && b < other.pairs.length) {
				int left = pairs[a];
				int right = other.pairs[b];
				if (left < right) {
					a++;
				} else if (left > right) {
					b++;
				} else {
					common++;
					a++;
					b++;
				}
			}
			return common;
		}
	}
}

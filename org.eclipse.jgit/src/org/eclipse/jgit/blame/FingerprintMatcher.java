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
import org.eclipse.jgit.diff.RawText;

/** Matches changed lines to similar lines in another version of a file. */
final class FingerprintMatcher {
	static final int LOCAL_SEARCH_RADIUS = 10;

	static final int LOCAL_MINIMUM_SCORE = 1;

	static final int FILE_MINIMUM_SCORE = 10;

	private final Fingerprint[] candidates;

	FingerprintMatcher(RawText candidateText) {
		candidates = new Fingerprint[candidateText.size()];
		for (int line = 0; line < candidates.length; line++) {
			candidates[line] = fingerprint(candidateText, line);
		}
	}

	/**
	 * Find the most similar candidate line.
	 *
	 * @param changedText
	 *            text containing the changed line.
	 * @param changedLine
	 *            line to match.
	 * @param expectedPosition
	 *            expected position in the candidate text.
	 * @return zero-based candidate line, or {@code -1} if none is acceptable.
	 */
	int findMatch(RawText changedText, int changedLine,
			int expectedPosition) {
		if (candidates.length == 0) {
			return -1;
		}

		Fingerprint changed = fingerprint(changedText, changedLine);
		int begin = Math.max(0, expectedPosition - LOCAL_SEARCH_RADIUS);
		int end = Math.min(candidates.length,
				expectedPosition + LOCAL_SEARCH_RADIUS + 1);
		int local = bestMatch(changed, begin, end);
		if (local >= 0
				&& changed.similarity(candidates[local]) >= LOCAL_MINIMUM_SCORE) {
			return local;
		}

		int anywhere = bestMatch(changed, 0, candidates.length);
		if (anywhere >= 0 && changed
				.similarity(candidates[anywhere]) >= FILE_MINIMUM_SCORE) {
			return anywhere;
		}
		return -1;
	}

	private int bestMatch(Fingerprint changed, int begin, int end) {
		int bestLine = -1;
		int bestScore = -1;
		for (int line = begin; line < end; line++) {
			int score = changed.similarity(candidates[line]);
			if (score > bestScore) {
				bestLine = line;
				bestScore = score;
			}
		}
		return bestLine;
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

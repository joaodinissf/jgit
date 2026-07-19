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

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.diff.EditList;
import org.eclipse.jgit.diff.RawText;
import org.junit.Test;

public class FingerprintMatcherTest {
	@Test
	public void currentEditAcceptsZeroSimilarity() {
		Edit edit = new Edit(0, 1, 0, 1);
		assertEquals(0, match(new String[] { "ab" }, "cd", edit));
		assertEquals(0, match(new String[] { "abc" }, "abx", edit));
		assertEquals(0, match(new String[] { "abcd" }, "abcd", edit));
	}

	@Test
	public void currentEditCandidatesAreUsedOnce() {
		Edit edit = new Edit(0, 1, 0, 2);
		EditList edits = edits(edit);
		FingerprintMatcher matcher = new FingerprintMatcher(
				text("abcdefghij"), edits);
		RawText changed = text("abcdefghij", "abcdefghij");
		int[] matches = matcher.findMatches(changed, new int[] { 0, 1 },
				new Edit[] { edit, edit });
		assertEquals(0, matches[0]);
		assertEquals(-1, matches[1]);
	}

	@Test
	public void wholeFileAcceptanceFloor() {
		Edit edit = new Edit(0, 0, 0, 1);
		String[] scoreEight = filler(12);
		scoreEight[11] = "abcdefghi";
		assertEquals(-1, match(scoreEight, "abcdefghi", edit));

		String[] scoreNine = filler(12);
		scoreNine[11] = "abcdefghij";
		assertEquals(11, match(scoreNine, "abcdefghij", edit));
	}

	@Test
	public void repeatedBigramsRetainMultiplicity() {
		String nineA = repeat("abx", 9);
		String nineB = repeat("aby", 9);
		assertEquals(9, similarity(nineA, nineB));
		String[] scoreNine = filler(12);
		scoreNine[11] = nineA;
		assertEquals(11,
				match(scoreNine, nineB, new Edit(0, 0, 0, 1)));
	}

	@Test
	public void tiesChooseNearestThenLater() {
		String[] candidates = filler(9);
		candidates[0] = "abcdefghij";
		candidates[7] = "abcdefghij";
		assertEquals(7,
				match(candidates, "abcdefghij", new Edit(5, 5, 0, 1)));

		candidates[0] = "ZZ";
		candidates[3] = "abcdefghij";
		assertEquals(7,
				match(candidates, "abcdefghij", new Edit(5, 5, 0, 1)));
	}

	@Test
	public void changedCandidateCanMoveBetweenEdits() {
		String[] candidates = filler(12);
		candidates[0] = "abcdefghijklmnopqrst";
		candidates[11] = "abcdefghij";
		Edit other = new Edit(0, 1, 0, 1);
		Edit current = new Edit(5, 5, 5, 6);
		FingerprintMatcher matcher = new FingerprintMatcher(text(candidates),
				edits(other, current));
		String[] changed = filler(12);
		changed[5] = "abcdefghijklmnopqrst";
		assertEquals(0,
				matcher.findMatch(text(changed), 5, current));
	}

	@Test
	public void higherCertaintyClaimWinsChangedCandidate() {
		String[] candidates = filler(6);
		candidates[0] = "abcdefghij";
		Edit replacement = new Edit(0, 1, 0, 1);
		Edit insertion = new Edit(5, 5, 5, 6);
		FingerprintMatcher matcher = new FingerprintMatcher(text(candidates),
				edits(replacement, insertion));
		String[] changed = filler(6);
		changed[0] = "xxxxxxxxxx";
		changed[5] = "abcdefghij";
		int[] matches = matcher.findMatches(text(changed),
				new int[] { 0, 5 }, new Edit[] { replacement, insertion });
		assertEquals(-1, matches[0]);
		assertEquals(0, matches[1]);
	}

	@Test
	public void competingEditedCandidateRaisesWholeFileFloor() {
		String oldLicense = " * are made available under the terms of the "
				+ "Eclipse Public License v1.0";
		String newLicense = " * are made available under the terms of the "
				+ "Eclipse Public License 2.0";
		String spdx = " * SPDX-License-Identifier: EPL-2.0";
		String runner = "public Object execute(ExecutionEvent event) throws "
				+ "ExecutionException {";
		assertEquals(12, similarity(oldLicense, spdx));
		assertEquals(9, similarity(runner, spdx));
		Edit edit = new Edit(0, 1, 0, 2);
		FingerprintMatcher matcher = new FingerprintMatcher(
				text(oldLicense, runner), edits(edit));
		int[] matches = matcher.findMatches(text(newLicense, spdx),
				new int[] { 0, 1 }, new Edit[] { edit, edit });
		assertEquals(0, matches[0]);
		assertEquals(-1, matches[1]);

		String strongerRunner = spdx.substring(0, 11) + "~~~";
		assertEquals(10, similarity(strongerRunner, spdx));
		matcher = new FingerprintMatcher(text(oldLicense, strongerRunner),
				edits(edit));
		matches = matcher.findMatches(text(newLicense, spdx),
				new int[] { 0, 1 }, new Edit[] { edit, edit });
		assertEquals(0, matches[0]);
		assertEquals(1, matches[1]);
	}

	@Test
	public void reusableCandidatesAllowCrossedMatches() {
		String left = "alpha-alpha-alpha-alpha";
		String right = "beta-beta-beta-beta";
		String[] candidates = filler(7);
		candidates[0] = left;
		candidates[6] = right;
		Edit edit = new Edit(2, 2, 0, 2);
		FingerprintMatcher matcher = new FingerprintMatcher(text(candidates),
				edits(edit));
		RawText changed = text(right + '!', left + '!');
		assertEquals(6, matcher.findMatch(changed, 0, edit));
		assertEquals(0, matcher.findMatch(changed, 1, edit));
	}

	@Test
	public void normalizesAsciiCaseAndWhitespaceRuns() {
		assertEquals(9, similarity("Alpha Beta", "ALPHA BETA"));
		assertEquals(15,
				similarity("alpha\t\tbeta   gamma", "alpha beta gamma"));
	}

	@Test
	public void whitespaceSeparatorsAreNotDeleted() {
		String[] candidates = filler(12);
		candidates[11] = "abcdefghijkl";
		assertEquals(-1, match(candidates, "ab cd ef gh ij kl",
				new Edit(0, 0, 0, 1)));
	}

	private static int match(String[] candidates, String changed,
			Edit edit) {
		return new FingerprintMatcher(text(candidates), edits(edit))
				.findMatch(text(changed), edit.getBeginB(), edit);
	}

	private static EditList edits(Edit... entries) {
		EditList edits = new EditList(entries.length);
		edits.addAll(Arrays.asList(entries));
		return edits;
	}

	private static int similarity(String a, String b) {
		return FingerprintMatcher.similarity(text(a), 0, text(b), 0);
	}

	private static RawText text(String... lines) {
		return new RawText((String.join("\n", lines) + "\n")
				.getBytes(StandardCharsets.UTF_8));
	}

	private static String[] filler(int count) {
		String[] lines = new String[count];
		Arrays.fill(lines, "ZZ");
		return lines;
	}

	private static String repeat(String value, int count) {
		return value.repeat(count);
	}
}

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

import org.eclipse.jgit.diff.RawText;
import org.junit.Test;

public class FingerprintMatcherTest {
	@Test
	public void localAcceptanceFloor() {
		assertEquals(-1, match(new String[] { "ab" }, "cd", 0));
		assertEquals(0, match(new String[] { "abc" }, "abx", 0));
		assertEquals(0, match(new String[] { "abcd" }, "abcd", 0));
	}

	@Test
	public void localWindowHasFixedInclusiveRadius() {
		String[] atEleven = filler(12);
		atEleven[11] = "abcdef";
		assertEquals(-1, match(atEleven, "abcdef", 0));

		String[] atTen = filler(11);
		atTen[10] = "abcdef";
		assertEquals(10, match(atTen, "abcdef", 0));

		String[] before = filler(12);
		before[0] = "abcdef";
		assertEquals(0, match(before, "abcdef", 10));
		assertEquals(-1, match(before, "abcdef", 11));
	}

	@Test
	public void wholeFileAcceptanceFloor() {
		String[] scoreNine = filler(12);
		scoreNine[11] = "abcdefghij";
		assertEquals(-1, match(scoreNine, "abcdefghij", 0));

		String[] scoreTen = filler(12);
		scoreTen[11] = "abcdefghijk";
		assertEquals(11, match(scoreTen, "abcdefghijk", 0));

		String[] scoreFourteen = filler(12);
		scoreFourteen[11] = "abcdefghijklmno";
		assertEquals(11, match(scoreFourteen, "abcdefghijklmno", 0));
	}

	@Test
	public void repeatedBigramsRetainMultiplicity() {
		String nineA = repeat("abx", 9);
		String nineB = repeat("aby", 9);
		assertEquals(9, similarity(nineA, nineB));
		String[] scoreNine = filler(12);
		scoreNine[11] = nineA;
		assertEquals(-1, match(scoreNine, nineB, 0));

		String elevenA = repeat("abx", 11);
		String elevenB = repeat("aby", 11);
		assertEquals(11, similarity(elevenA, elevenB));
		String[] scoreEleven = filler(12);
		scoreEleven[11] = elevenA;
		assertEquals(11, match(scoreEleven, elevenB, 0));
	}

	@Test
	public void similarityWinsAndTiesChooseLeftmost() {
		String[] candidates = filler(11);
		candidates[0] = "abcdef";
		candidates[5] = "abxxxx";
		candidates[10] = "abcdef";
		assertEquals(0, match(candidates, "abcdef", 5));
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
		assertEquals(-1, match(candidates, "ab cd ef gh ij kl", 0));
	}

	private static int match(String[] candidates, String changed,
			int expected) {
		return new FingerprintMatcher(text(candidates)).findMatch(text(changed),
				0, expected);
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

/*
 * Copyright (C) 2011, Google Inc. and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */

package org.eclipse.jgit.blame;

import java.util.Objects;

import org.eclipse.jgit.blame.BlameResult.LineStatus;
import org.eclipse.jgit.revwalk.RevCommit;

/**
 * Region of the result that still needs to be computed.
 * <p>
 * Regions are held in a singly-linked-list by {@link Candidate} using the
 * {@link Candidate#regionList} field. The list is kept in sorted order by
 * {@link #resultStart}.
 */
class Region {
	/** Next entry in the region linked list. */
	Region next;

	/** First position of this region in the result file blame is computing. */
	int resultStart;

	/** First position in the {@link Candidate} that owns this Region. */
	int sourceStart;

	/** Length of the region, always &gt;= 1. */
	int length;

	/** Effect of ignored revisions on this region. */
	LineStatus status = LineStatus.NORMAL;

	/** Commit this region was carried to when an ignored edit was bypassed. */
	RevCommit previousCommit;

	/** Path this region was carried to when an ignored edit was bypassed. */
	String previousPath;

	Region(int rs, int ss, int len) {
		resultStart = rs;
		sourceStart = ss;
		length = len;
	}

	/**
	 * Copy the entire result region, but at a new source position.
	 *
	 * @param newSource
	 *            the new source position.
	 * @return the same result region, but offset for a new source.
	 */
	Region copy(int newSource) {
		return copyMetadataTo(new Region(resultStart, newSource, length));
	}

	/**
	 * Split the region, assigning a new source position to the first half.
	 *
	 * @param newSource
	 *            the new source position.
	 * @param newLen
	 *            length of the new region.
	 * @return the first half of the region, at the new source.
	 */
	Region splitFirst(int newSource, int newLen) {
		return copyMetadataTo(new Region(resultStart, newSource, newLen));
	}

	private Region copyMetadataTo(Region target) {
		target.status = status;
		target.previousCommit = previousCommit;
		target.previousPath = previousPath;
		return target;
	}

	boolean canCoalesce(Region other) {
		return status == other.status
				&& Objects.equals(previousCommit, other.previousCommit)
				&& Objects.equals(previousPath, other.previousPath);
	}

	/**
	 * Edit this region to remove the first {@code d} elements.
	 *
	 * @param d
	 *            number of elements to remove from the start of this region.
	 */
	void slideAndShrink(int d) {
		resultStart += d;
		sourceStart += d;
		length -= d;
	}

	Region deepCopy() {
		Region head = copy(sourceStart);
		Region tail = head;
		for (Region n = next; n != null; n = n.next) {
			Region q = n.copy(n.sourceStart);
			tail.next = q;
			tail = q;
		}
		return head;
	}

	@Override
	public String toString() {
		StringBuilder buf = new StringBuilder();
		Region r = this;
		do {
			if (r != this)
				buf.append(',');
			buf.append(r.resultStart);
			buf.append('-');
			buf.append(r.resultStart + r.length);
			r = r.next;
		} while (r != null);
		return buf.toString();
	}
}

/*
 * Copyright (C) 2011, 2019 GitHub Inc. and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Distribution License v. 1.0 which is available at
 * https://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */
package org.eclipse.jgit.api;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.eclipse.jgit.annotations.Nullable;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.JGitInternalException;
import org.eclipse.jgit.blame.BlameGenerator;
import org.eclipse.jgit.blame.BlameResult;
import org.eclipse.jgit.blame.IgnoreRevsFile;
import org.eclipse.jgit.diff.DiffAlgorithm;
import org.eclipse.jgit.diff.RawTextComparator;
import org.eclipse.jgit.lib.AnyObjectId;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;

/**
 * Blame command for building a {@link org.eclipse.jgit.blame.BlameResult} for a
 * file path.
 */
public class BlameCommand extends GitCommand<BlameResult> {

	private String path;

	private DiffAlgorithm diffAlgorithm;

	private RawTextComparator textComparator;

	private ObjectId startCommit;

	private Collection<ObjectId> reverseEndCommits;

	private Boolean followFileRenames;

	private Collection<ObjectId> ignoreRevs;

	private String ignoreRevsFilePath;

	/**
	 * Constructor for BlameCommand
	 *
	 * @param repo
	 *            the {@link org.eclipse.jgit.lib.Repository}
	 */
	public BlameCommand(Repository repo) {
		super(repo);
	}

	/**
	 * Set file path.
	 *
	 * @param filePath
	 *            file path (with <code>/</code> as separator)
	 * @return this command
	 */
	public BlameCommand setFilePath(String filePath) {
		this.path = filePath;
		return this;
	}

	/**
	 * Set diff algorithm
	 *
	 * @param diffAlgorithm
	 *            a {@link org.eclipse.jgit.diff.DiffAlgorithm} object.
	 * @return this command
	 */
	public BlameCommand setDiffAlgorithm(DiffAlgorithm diffAlgorithm) {
		this.diffAlgorithm = diffAlgorithm;
		return this;
	}

	/**
	 * Set raw text comparator
	 *
	 * @param textComparator
	 *            a {@link org.eclipse.jgit.diff.RawTextComparator}
	 * @return this command
	 */
	public BlameCommand setTextComparator(RawTextComparator textComparator) {
		this.textComparator = textComparator;
		return this;
	}

	/**
	 * Set start commit id
	 *
	 * @param commit
	 *            id of a commit
	 * @return this command
	 */
	public BlameCommand setStartCommit(AnyObjectId commit) {
		this.startCommit = commit.toObjectId();
		return this;
	}

	/**
	 * Enable (or disable) following file renames.
	 * <p>
	 * If true renames are followed using the standard FollowFilter behavior
	 * used by RevWalk (which matches {@code git log --follow} in the C
	 * implementation). This is not the same as copy/move detection as
	 * implemented by the C implementation's of {@code git blame -M -C}.
	 *
	 * @param follow
	 *            enable following.
	 * @return {@code this}
	 */
	public BlameCommand setFollowFileRenames(boolean follow) {
		followFileRenames = Boolean.valueOf(follow);
		return this;
	}

	/**
	 * Set revisions whose changes should be ignored when assigning blame.
	 * <p>
	 * Lines changed by an ignored revision are attributed to the previous
	 * revision that touched them, matching C git's
	 * {@code blame --ignore-rev}. See
	 * {@link BlameGenerator#setIgnoreRevs(Collection)} for the exact
	 * semantics. These revisions are ignored in addition to any listed in
	 * the file named by the {@code blame.ignoreRevsFile} configuration
	 * option or {@link #setIgnoreRevsFile(String)}.
	 *
	 * @param revs
	 *            revisions to ignore; {@code null} or empty to ignore none.
	 * @return this command
	 * @since 7.8
	 */
	public BlameCommand setIgnoreRevs(
			@Nullable Collection<? extends AnyObjectId> revs) {
		if (revs == null) {
			ignoreRevs = null;
		} else {
			ignoreRevs = new ArrayList<>();
			for (AnyObjectId rev : revs) {
				ignoreRevs.add(rev.toObjectId());
			}
		}
		return this;
	}

	/**
	 * Add a revision whose changes should be ignored when assigning blame.
	 *
	 * @param rev
	 *            revision to ignore.
	 * @return this command
	 * @see #setIgnoreRevs(Collection)
	 * @since 7.8
	 */
	public BlameCommand addIgnoreRev(AnyObjectId rev) {
		if (ignoreRevs == null) {
			ignoreRevs = new ArrayList<>();
		}
		ignoreRevs.add(rev.toObjectId());
		return this;
	}

	/**
	 * Set a file listing revisions to ignore when assigning blame.
	 * <p>
	 * Files named by the {@code blame.ignoreRevsFile} configuration option
	 * are always processed first, an empty configuration value clearing
	 * the revisions collected so far as git documents (git's own
	 * implementation currently applies the clearing only to the command
	 * line option). A file set here is processed after
	 * the configured ones. An empty string disables file-based ignoring
	 * entirely, including configured files (stronger than C git's
	 * {@code --ignore-revs-file=""}, which only clears revisions already
	 * collected). Only a single file can be set through this method;
	 * several files can be processed by naming them in repeated
	 * {@code blame.ignoreRevsFile} configuration entries. Relative paths
	 * are resolved against the working tree root. Each file must contain
	 * one full object id per line; blank lines and lines starting with
	 * {@code '#'} are ignored.
	 *
	 * @param path
	 *            file to read ignored revisions from; an empty string to
	 *            disable file-based ignoring entirely; {@code null} to use
	 *            only the configuration (default).
	 * @return this command
	 * @since 7.8
	 */
	public BlameCommand setIgnoreRevsFile(@Nullable String path) {
		this.ignoreRevsFilePath = path;
		return this;
	}

	/**
	 * Configure the command to compute reverse blame (history of deletes).
	 *
	 * @param start
	 *            oldest commit to traverse from. The result file will be loaded
	 *            from this commit's tree.
	 * @param end
	 *            most recent commit to stop traversal at. Usually an active
	 *            branch tip, tag, or HEAD.
	 * @return {@code this}
	 * @throws java.io.IOException
	 *             the repository cannot be read.
	 */
	public BlameCommand reverse(AnyObjectId start, AnyObjectId end)
			throws IOException {
		return reverse(start, Collections.singleton(end.toObjectId()));
	}

	/**
	 * Configure the generator to compute reverse blame (history of deletes).
	 *
	 * @param start
	 *            oldest commit to traverse from. The result file will be loaded
	 *            from this commit's tree.
	 * @param end
	 *            most recent commits to stop traversal at. Usually an active
	 *            branch tip, tag, or HEAD.
	 * @return {@code this}
	 * @throws java.io.IOException
	 *             the repository cannot be read.
	 */
	public BlameCommand reverse(AnyObjectId start, Collection<ObjectId> end)
			throws IOException {
		startCommit = start.toObjectId();
		reverseEndCommits = new ArrayList<>(end);
		return this;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Generate a list of lines with information about when the lines were
	 * introduced into the file path.
	 */
	@Override
	public BlameResult call() throws GitAPIException {
		checkCallable();
		try (BlameGenerator gen = new BlameGenerator(repo, path)) {
			if (diffAlgorithm != null)
				gen.setDiffAlgorithm(diffAlgorithm);
			if (textComparator != null)
				gen.setTextComparator(textComparator);
			if (followFileRenames != null)
				gen.setFollowFileRenames(followFileRenames.booleanValue());
			Set<ObjectId> ignore = getEffectiveIgnoreRevs();
			if (!ignore.isEmpty())
				gen.setIgnoreRevs(ignore);

			if (reverseEndCommits != null)
				gen.reverse(startCommit, reverseEndCommits);
			else if (startCommit != null)
				gen.push(null, startCommit);
			else {
				gen.prepareHead();
			}
			return gen.computeBlameResult();
		} catch (IOException e) {
			throw new JGitInternalException(e.getMessage(), e);
		}
	}

	private Set<ObjectId> getEffectiveIgnoreRevs() throws IOException {
		Set<ObjectId> ignore;
		if (ignoreRevsFilePath != null && ignoreRevsFilePath.isEmpty()) {
			// Do not read any ignore-revs files, not even configured
			// ones: unlike C git's --ignore-revs-file="", which merely
			// clears revisions already collected, this API contract lets
			// callers disable file-based ignoring even when a configured
			// file is missing or broken.
			ignore = new HashSet<>();
		} else {
			ignore = IgnoreRevsFile.resolve(repo,
					ignoreRevsFilePath == null ? Collections.emptyList()
							: Collections.singletonList(ignoreRevsFilePath));
		}
		if (ignoreRevs != null) {
			ignore.addAll(ignoreRevs);
		}
		return ignore;
	}
}

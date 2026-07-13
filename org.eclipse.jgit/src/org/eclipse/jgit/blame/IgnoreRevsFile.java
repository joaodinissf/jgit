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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.errors.InvalidObjectIdException;
import org.eclipse.jgit.internal.JGitText;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.util.FS;

/**
 * Parses files listing revisions to ignore during blame, such as
 * {@code .git-blame-ignore-revs}, as named by the {@code blame.ignoreRevsFile}
 * configuration option.
 * <p>
 * The file format matches the one used by C git for
 * {@code blame --ignore-revs-file} (and {@code fsck.skipList}): one full
 * object id per line, with blank lines and comment lines starting with
 * {@code '#'} ignored. Abbreviated ids are not permitted.
 *
 * @since 7.8
 */
public final class IgnoreRevsFile {

	private IgnoreRevsFile() {
		// static utility
	}

	/**
	 * Collect the revisions to ignore during blame for a repository.
	 * <p>
	 * Files named by the {@code blame.ignoreRevsFile} configuration option
	 * are processed first, then the given files, matching C git's
	 * processing order: revisions accumulate across files, and an empty
	 * file name clears the revisions collected so far. If no file is
	 * configured or given, the conventional
	 * {@code .git-blame-ignore-revs} file in the root of the working tree
	 * is used when present, following the convention of GitHub's blame
	 * view; unlike a configured file, its absence is not an error.
	 * Relative file names are resolved against the working tree root, and
	 * {@code ~/} against the user home directory.
	 *
	 * @param repo
	 *            repository to read configuration and files from.
	 * @param files
	 *            additional files to process after the configured ones,
	 *            like C git's repeatable {@code --ignore-revs-file}; may
	 *            be empty.
	 * @return mutable set of the collected object ids; empty if nothing is
	 *         ignored.
	 * @throws java.io.IOException
	 *             a file cannot be read, or an entry is not a full object
	 *             id.
	 */
	public static Set<ObjectId> resolve(Repository repo, List<String> files)
			throws IOException {
		Set<ObjectId> ignore = new HashSet<>();
		String[] configured = repo.getConfig().getStringList(
				ConfigConstants.CONFIG_BLAME_SECTION, null,
				ConfigConstants.CONFIG_KEY_IGNORE_REVS_FILE);
		for (String value : configured) {
			if (value.isEmpty()) {
				ignore.clear();
			} else {
				ignore.addAll(parse(resolvePath(repo, value)));
			}
		}
		for (String value : files) {
			if (value.isEmpty()) {
				ignore.clear();
			} else {
				ignore.addAll(parse(resolvePath(repo, value)));
			}
		}
		if (configured.length == 0 && files.isEmpty() && !repo.isBare()) {
			Path conventional = resolvePath(repo,
					Constants.DOT_GIT_BLAME_IGNORE_REVS);
			if (Files.exists(conventional)) {
				ignore.addAll(parse(conventional));
			}
		}
		return ignore;
	}

	private static Path resolvePath(Repository repo, String fileName) {
		FS fs = repo.getFS();
		if (fileName.startsWith("~/")) { //$NON-NLS-1$
			return fs.resolve(fs.userHome(), fileName.substring(2)).toPath();
		}
		File resolveAgainst = repo.isBare() ? repo.getDirectory()
				: repo.getWorkTree();
		return fs.resolve(resolveAgainst, fileName).toPath();
	}

	/**
	 * Parse a file listing revisions to ignore during blame.
	 *
	 * @param file
	 *            the file to parse.
	 * @return the object ids listed in the file; empty if the file contains
	 *         only blank and comment lines.
	 * @throws java.io.IOException
	 *             the file cannot be read, or an entry is not a full object
	 *             id.
	 */
	public static Set<ObjectId> parse(Path file) throws IOException {
		Set<ObjectId> result = new HashSet<>();
		List<String> lines = Files.readAllLines(file);
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i).trim();
			if (line.isEmpty() || line.charAt(0) == '#') {
				continue;
			}
			try {
				result.add(ObjectId.fromString(line));
			} catch (InvalidObjectIdException e) {
				IOException err = new IOException(MessageFormat.format(
						JGitText.get().invalidIgnoreRevsFileEntry, file,
						Integer.valueOf(i + 1), line));
				err.initCause(e);
				throw err;
			}
		}
		return result;
	}
}

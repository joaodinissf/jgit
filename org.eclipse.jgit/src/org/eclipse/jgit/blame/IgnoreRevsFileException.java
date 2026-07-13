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

import java.io.IOException;

/**
 * Thrown when a file listing revisions to ignore during blame cannot be
 * read, or contains an entry that is not a full object id.
 * <p>
 * Callers can use this type to distinguish a broken ignore-revs file from
 * other I/O failures during blame, for example to retry without ignoring.
 *
 * @since 7.8
 */
public class IgnoreRevsFileException extends IOException {

	private static final long serialVersionUID = 1L;

	/**
	 * Create an exception without a cause.
	 *
	 * @param message
	 *            error description.
	 */
	public IgnoreRevsFileException(String message) {
		super(message);
	}

	/**
	 * Create an exception with a cause.
	 *
	 * @param message
	 *            error description.
	 * @param cause
	 *            the underlying failure.
	 */
	public IgnoreRevsFileException(String message, Throwable cause) {
		super(message, cause);
	}
}

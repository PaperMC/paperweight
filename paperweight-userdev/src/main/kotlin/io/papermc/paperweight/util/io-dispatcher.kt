/*
 * paperweight is a Gradle plugin for the PaperMC project.
 *
 * Copyright (c) 2023 Kyle Wood (DenWav)
 *                    Contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation;
 * version 2.1 only, no later versions.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 * USA
 */

package io.papermc.paperweight.util

import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import org.gradle.api.logging.Logging

private val ioDispatcherCount = AtomicInteger(0)

fun ioDispatcher(name: String): ExecutorCoroutineDispatcher =
    Executors.newFixedThreadPool(
        Runtime.getRuntime().availableProcessors(),
        object : ThreadFactory {
            val id = ioDispatcherCount.getAndIncrement()
            val logger = Logging.getLogger("$name-ioDispatcher-$id")
            val count = AtomicInteger(0)

            override fun newThread(r: Runnable): Thread {
                val thr = Thread(r, "$name-ioDispatcher-$id-Thread-${count.getAndIncrement()}")
                thr.setUncaughtExceptionHandler { thread, ex ->
                    logger.error("Uncaught exception in thread $thread", ex)
                }
                thr.isDaemon = true
                return thr
            }
        }
    ).asCoroutineDispatcher()

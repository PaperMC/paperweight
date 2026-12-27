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

package io.papermc.paperweight.attribute

import org.gradle.api.Named
import org.gradle.api.attributes.Attribute

interface DevBundleOutput : Named {
    companion object {
        val ATTRIBUTE = Attribute.of(
            "io.papermc.paperweight.dev-bundle-output",
            DevBundleOutput::class.java
        )

        /** The patches and Paperclip. Also has [VERSION_ATTRIBUTE] and [MINECRAFT_VERSION_ATTRIBUTE]. */
        const val ZIP = "zip"

        /** No files, only a dependency on mache. */
        const val MACHE = "mache"

        const val SERVER_DEPENDENCIES = "serverDependencies"

        /** The bundle's data version. Bundles older than version 9 don't have it, they only say it in the zip. */
        val VERSION_ATTRIBUTE: Attribute<Int> = Attribute.of(
            "io.papermc.paperweight.dev-bundle-version",
            Int::class.javaObjectType
        )

        val MINECRAFT_VERSION_ATTRIBUTE: Attribute<String> = Attribute.of(
            "io.papermc.minecraft-version",
            String::class.java
        )
    }
}

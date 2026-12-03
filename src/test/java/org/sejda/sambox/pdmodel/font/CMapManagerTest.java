/*
 * Created on 03/12/26
 * Copyright 2026 by Sober Lemur S.r.l. (info@soberlemur.com).
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sejda.sambox.pdmodel.font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CMapManagerTest
{
    private static final String INVALID_NAME = "Invalid predefined CMap name: ";

    @Test
    void predefinedCMap() throws IOException
    {
        var cmap = CMapManager.getPredefinedCMap("UniJIS-UCS2-H");
        assertEquals("UniJIS-UCS2-H", cmap.getName());
        assertSame(cmap, CMapManager.getPredefinedCMap("UniJIS-UCS2-H"));
    }

    @Test
    void identityCMap() throws IOException
    {
        var cmap = CMapManager.getPredefinedCMap("Identity-H");
        assertEquals("Identity-H", cmap.getName());
        assertSame(cmap, CMapManager.getPredefinedCMap("Identity-H"));
    }

    @Test
    @DisplayName("A valid name with no CMap behind it is refused by fontbox")
    void unknownCMap()
    {
        var e = assertThrows(IOException.class, () -> CMapManager.getPredefinedCMap("Unknown-H"));
        assertEquals("Error: Could not find referenced cmap stream Unknown-H", e.getMessage());
    }

    @Test
    @DisplayName("An absolute resource path is refused")
    void absoluteResourcePath()
    {
        assertRefused("/META-INF/NOTICE");
    }

    @Test
    @DisplayName("A path to a real CMap program is refused")
    void pathToCMapProgram()
    {
        assertRefused("/org/apache/fontbox/cmap/H");
    }

    @Test
    void relativeResourceName()
    {
        assertRefused("CMapParser.class");
    }

    @Test
    void nullName()
    {
        assertRefused(null);
    }

    @Test
    void emptyName()
    {
        assertRefused("");
    }

    private static void assertRefused(String name)
    {
        var e = assertThrows(IOException.class, () -> CMapManager.getPredefinedCMap(name));
        assertEquals(INVALID_NAME + name, e.getMessage());
    }
}

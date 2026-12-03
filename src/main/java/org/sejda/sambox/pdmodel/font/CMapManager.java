/*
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

import static java.util.Objects.nonNull;
import static org.sejda.commons.util.RequireUtils.requireIOCondition;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.apache.fontbox.cmap.CMap;
import org.apache.fontbox.cmap.CMapParser;

/**
 * CMap resource loader and cache.
 */
public final class CMapManager
{
    private static final Map<String, CMap> CMAP_CACHE = new ConcurrentHashMap<>();

    private static final Pattern PREDEFINED_CMAP_NAME = Pattern.compile("[A-Za-z0-9-]+");

    private CMapManager()
    {
    }

    /**
     * Returns the predefined CMap with the given name. Only letters, digits and hyphens are
     * accepted, so a name read from a document can't reach other classpath resources.
     *
     * @return the predefined CMap, never null
     * @throws IOException if the name is not valid or the CMap can't be loaded
     */
    public static CMap getPredefinedCMap(String cMapName) throws IOException
    {
        requireIOCondition(nonNull(cMapName) && PREDEFINED_CMAP_NAME.matcher(cMapName).matches(),
                "Invalid predefined CMap name: " + cMapName);
        CMap cmap = CMAP_CACHE.get(cMapName);
        if (cmap != null)
        {
            return cmap;
        }

        CMap targetCmap = new CMapParser().parsePredefined(cMapName);
        CMAP_CACHE.put(cMapName, targetCmap);
        return targetCmap;
    }

    /**
     * @return the CMap parsed from the stream, null if the stream is null
     */
    public static CMap parseCMap(InputStream cMapStream) throws IOException
    {
        if (nonNull(cMapStream))
        {
            return new CMapParser().parse(cMapStream);
        }
        return null;
    }
}

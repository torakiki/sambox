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
package org.sejda.sambox.pdmodel.font.encoding;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSObjectable;

/**
 * A PostScript encoding vector, maps character codes to glyph names.
 *
 * @author Ben Litchfield
 */
public abstract class Encoding implements COSObjectable
{
    protected static final int CHAR_CODE = 0;
    protected static final int CHAR_NAME = 1;

    /**
     * This will get an encoding by name. May return null.
     *
     * @param name The name of the encoding to get.
     * @return The encoding that matches the name.
     */
    public static Encoding getInstance(COSName name)
    {
        if (COSName.STANDARD_ENCODING.equals(name))
        {
            return StandardEncoding.INSTANCE;
        }
        if (COSName.WIN_ANSI_ENCODING.equals(name))
        {
            return WinAnsiEncoding.INSTANCE;
        }
        if (COSName.MAC_ROMAN_ENCODING.equals(name))
        {
            return MacRomanEncoding.INSTANCE;
        }
        if (COSName.MAC_EXPERT_ENCODING.equals(name))
        {
            return MacExpertEncoding.INSTANCE;
        }
        return null;
    }

    /**
     * code-to-name map. Derived classes should not modify the map after class construction.
     */
    protected final Map<Integer, String> codeToName = new HashMap<>(250);

    /**
     * name-to-code map. Derived classes should not modify the map after class construction.
     */
    protected final Map<String, Integer> inverted = new HashMap<>(250);

    /**
     * code-to-name map of the duplicate codes that mean a character different from their glyph.
     * Derived classes should not modify the map after class construction.
     *
     * @see #addDuplicate(int, String, String)
     */
    protected final Map<Integer, String> unicodeMappingNames = new HashMap<>();

    /**
     * Returns an unmodifiable view of the code -&gt; name mapping.
     *
     * @return the code -&gt; name map
     */
    public Map<Integer, String> getCodeToNameMap()
    {
        return Collections.unmodifiableMap(codeToName);
    }

    /**
     * Returns an unmodifiable view of the name -&gt; code mapping. More than one name may map to
     * the same code.
     *
     * @return the name -&gt; code map
     */
    public Map<String, Integer> getNameToCodeMap()
    {
        return Collections.unmodifiableMap(inverted);
    }

    /**
     * This will add a character encoding. An already existing mapping is preserved when creating
     * the reverse mapping. Should only be used during construction of the class.
     *
     * @param code character code
     * @param name PostScript glyph name
     * @see #overwrite(int, String)
     */
    protected void add(int code, String name)
    {
        codeToName.put(code, name);
        if (!inverted.containsKey(name))
        {
            inverted.put(name, code);
        }
    }

    /**
     * Adds a duplicate code of a glyph that means a different character, like WinAnsiEncoding 240,
     * typographically the same as space but meaning a nonbreaking space (ISO 32000-1 Annex D). The
     * code selects the glyph name, while the name of its meaning maps it to Unicode and can be
     * encoded with the code. Should only be used during construction of the class.
     *
     * @param code        character code
     * @param name        PostScript glyph name
     * @param unicodeName PostScript name used for Unicode mapping
     */
    protected void addDuplicate(int code, String name, String unicodeName)
    {
        add(code, name);
        unicodeMappingNames.put(code, unicodeName);
        inverted.putIfAbsent(unicodeName, code);
    }

    /**
     * This will add a character encoding. An already existing mapping is overwritten when creating
     * the reverse mapping.
     *
     * @param code character code
     * @param name PostScript glyph name
     * @see Encoding#add(int, String)
     */
    protected void overwrite(int code, String name)
    {
        // remove existing reverse mapping first
        String oldName = codeToName.get(code);
        if (oldName != null)
        {
            Integer oldCode = inverted.get(oldName);
            if (oldCode != null && oldCode == code)
            {
                inverted.remove(oldName);
            }
        }
        String oldUnicodeName = unicodeMappingNames.remove(code);
        if (oldUnicodeName != null)
        {
            inverted.remove(oldUnicodeName, code);
        }
        inverted.put(name, code);
        codeToName.put(code, name);
    }

    /**
     * Determines if the encoding has a mapping for the given name value.
     *
     * @param name PostScript glyph name
     */
    public boolean contains(String name)
    {
        return inverted.containsKey(name);
    }

    /**
     * Determines if the encoding has a mapping for the given code value.
     *
     * @param code character code
     */
    public boolean contains(int code)
    {
        return codeToName.containsKey(code);
    }

    /**
     * This will take a character code and get the name from the code.
     *
     * @param code character code
     * @return PostScript glyph name
     */
    public String getName(int code)
    {
        String name = codeToName.get(code);
        if (name != null)
        {
            return name;
        }
        return ".notdef";
    }

    /**
     * Returns the PostScript name used for Unicode mapping. This is normally the glyph name. For
     * example, WinAnsi code 0240 selects the space glyph but maps to Unicode via nbspace.
     *
     * @param code character code
     * @return PostScript name of the character
     * @see #getName(int)
     */
    public String getNameForUnicodeMapping(int code)
    {
        return unicodeMappingNames.getOrDefault(code, getName(code));
    }

    /**
     * Returns the name of this encoding.
     */
    public abstract String getEncodingName();
}

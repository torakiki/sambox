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
package org.sejda.sambox.pdmodel.interactive.action;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Optional.ofNullable;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;

import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSString;

/**
 * This represents a URI action that can be executed in a PDF document.
 *
 * @author Ben Litchfield
 * @author Panagiotis Toumasis
 */
public class PDActionURI extends PDAction
{
    /**
     * This type of action this object represents.
     */
    public static final String SUB_TYPE = "URI";

    /**
     * Default constructor.
     */
    public PDActionURI()
    {
        setSubType(SUB_TYPE);
    }

    /**
     * Constructor.
     *
     * @param a The action dictionary.
     */
    public PDActionURI(COSDictionary a)
    {
        super(a);
    }

    /**
     * This will get the type of action that the actions dictionary describes. It must be URI for a URI action.
     *
     * @return The S entry of the specific URI action dictionary.
     * @deprecated use {@link #getSubType() }.
     */
    @Deprecated
    public String getS()
    {
        return action.getNameAsString(COSName.S);
    }

    /**
     * This will set the type of action that the actions dictionary describes. It must be URI for a URI action.
     *
     * @param s The URI action.
     * @deprecated use {@link #getSubType() }.
     */
    @Deprecated
    public void setS(String s)
    {
        action.setName(COSName.S, s);
    }

    /**
     * This will get the uniform resource identifier to resolve. ISO 32000-1 requires 7-bit ASCII and ISO 32000-2 UTF-8;
     * values that are not valid UTF-8 are decoded as a PDF text string (UTF-16 with a byte order mark, or
     * PDFDocEncoding).
     *
     * @return The URI entry of the specific URI action dictionary or null if there isn't any.
     */
    public String getURI()
    {
        return ofNullable(action.getDictionaryObject(COSName.URI, COSString.class)).map(
                PDActionURI::decode).orElse(null);
    }

    private static String decode(COSString uri)
    {
        try
        {
            var decoded = UTF_8.newDecoder().decode(ByteBuffer.wrap(uri.getBytes())).toString();
            // a leading U+FEFF is a UTF-8 byte order mark
            return decoded.startsWith("\uFEFF") ? decoded.substring(1) : decoded;
        }
        catch (CharacterCodingException e)
        {
            return uri.getString();
        }
    }

    /**
     * This will set the uniform resource identifier to resolve, encoded in UTF-8 as required by ISO 32000-2. A 7-bit
     * ASCII URI, as required by ISO 32000-1, is written unchanged.
     *
     * @param uri The uniform resource identifier, null to remove it.
     */
    public void setURI(String uri)
    {
        action.setItem(COSName.URI,
                ofNullable(uri).map(u -> COSString.newInstance(u.getBytes(UTF_8))).orElse(null));
    }

    /**
     * This will specify whether to track the mouse position when the URI is resolved. Default value: false. This entry
     * applies only to actions triggered by the user's clicking an annotation; it is ignored for actions associated with
     * outline items or with a document's OpenAction entry.
     *
     * @return A flag specifying whether to track the mouse position when the URI is resolved.
     */
    public boolean shouldTrackMousePosition()
    {
        return this.action.getBoolean("IsMap", false);
    }

    /**
     * This will specify whether to track the mouse position when the URI is resolved.
     *
     * @param value The flag value.
     */
    public void setTrackMousePosition(boolean value)
    {
        this.action.setBoolean("IsMap", value);
    }
}

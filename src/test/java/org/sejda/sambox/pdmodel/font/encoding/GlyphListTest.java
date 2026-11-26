package org.sejda.sambox.pdmodel.font.encoding;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/*
 * Copyright 2026 Sober Lemur S.r.l.
 * Copyright 2026 Sejda BV
 *
 * Created 26/11/26
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
class GlyphListTest
{
    @Test
    void contains()
    {
        var agl = GlyphList.getAdobeGlyphList();
        assertTrue(agl.contains("B"));
        //both listed for U+0410
        assertTrue(agl.contains("Acyrillic"));
        assertTrue(agl.contains("afii10017"));
        assertFalse(agl.contains("uni0042"));
        assertFalse(agl.contains("B.alt"));
        assertFalse(agl.contains("chucknorris"));
    }

}
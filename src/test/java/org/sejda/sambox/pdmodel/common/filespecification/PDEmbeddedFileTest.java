/*
 * Created on 09/12/26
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
package org.sejda.sambox.pdmodel.common.filespecification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSName;

class PDEmbeddedFileTest
{
    @Test
    void modDateWrittenInParams() throws IOException
    {
        var modified = Instant.parse("2026-12-09T10:00:00Z");
        var file = new PDEmbeddedFile(new ByteArrayInputStream(new byte[0]));
        file.setModDate(modified);

        assertEquals(modified, file.getModDate().toInstant());
        assertNull(file.getCOSObject().getItem(COSName.MOD_DATE));
    }

    @Test
    void modDateKeepsCreationDate() throws IOException
    {
        var created = Instant.parse("2026-12-01T10:00:00Z");
        var file = new PDEmbeddedFile(new ByteArrayInputStream(new byte[0]));
        file.setCreationDate(created);
        file.setModDate(Instant.parse("2026-12-09T10:00:00Z"));

        assertEquals(created, file.getCreationDate().toInstant());
    }
}

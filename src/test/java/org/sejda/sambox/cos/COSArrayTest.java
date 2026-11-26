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
package org.sejda.sambox.cos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.pdmodel.PDPage;

/**
 * @author Andrea Vacondio
 *
 */
public class COSArrayTest
{

    @Test
    public void setNull()
    {
        COSArray victim = new COSArray();
        victim.growToSize(2);
        victim.set(1, null);
        assertNull(victim.get(1));
    }

    @Test
    public void setIndex()
    {
        COSArray victim = new COSArray();
        victim.growToSize(2);
        victim.set(1, COSInteger.THREE);
        assertEquals(COSInteger.THREE, victim.get(1));
    }

    @Test
    public void setNullCOSObjectable()
    {
        COSArray victim = new COSArray();
        victim.growToSize(2);
        victim.set(1, (COSObjectable) null);
        assertNull(victim.get(1));
    }

    @Test
    public void removeLast()
    {
        COSArray victim = new COSArray();
        victim.add(COSInteger.THREE);
        victim.add(COSNull.NULL);
        victim.add(COSBoolean.FALSE);
        assertEquals(3, victim.size());
        assertEquals(COSBoolean.FALSE, victim.removeLast());
        assertEquals(2, victim.size());
    }

    @Test
    public void removeLastEmptyArray()
    {
        COSArray victim = new COSArray();
        assertEquals(null, victim.removeLast());
    }

    @Test
    public void setIndexCOSObjectable()
    {
        COSArray victim = new COSArray();
        victim.growToSize(2);
        PDPage page = new PDPage();
        victim.set(1, page);
        assertEquals(page.getCOSObject(), victim.get(1));
    }

    @Test
    public void toList()
    {
        COSArray victim = new COSArray();
        victim.add(COSName.ANNOT);
        List<? extends COSBase> list = victim.toList();
        assertEquals(list.size(), 1);
        assertEquals(list.get(0), COSName.ANNOT);
    }

    @Test
    public void toFloat()
    {
        COSArray victim = new COSArray(COSInteger.ONE, new COSFloat(2.2f), COSName.AC);
        float[] array = victim.toFloatArray();
        assertEquals(array.length, 3);
        assertEquals(1f, array[0], 0);
        assertEquals(2.2f, array[1], 0);
        assertEquals(0f, array[2], 0);
    }

    @Test
    public void getObjectNullElement()
    {
        COSArray victim = new COSArray();
        victim.growToSize(1);
        assertNull(victim.getObject(0));
    }

    @Test
    public void getObjectCOSNull()
    {
        COSArray victim = new COSArray(COSNull.NULL);
        assertNull(victim.getObject(0));
    }

    @Test
    public void getObjectDirect()
    {
        COSArray victim = new COSArray(COSInteger.THREE);
        assertSame(COSInteger.THREE, victim.getObject(0));
    }

    @Test
    public void getObjectDereferencesIndirect()
    {
        COSArray victim = new COSArray(new IndirectCOSObjectReference(10, 0, COSName.ANNOT));
        assertSame(COSName.ANNOT, victim.getObject(0));
    }

    @Test
    public void getObjectIndirectToNothing()
    {
        COSArray victim = new COSArray(new IndirectCOSObjectReference(10, 0, null));
        assertNull(victim.getObject(0));
    }

    @Test
    public void getObjectOutOfBounds()
    {
        COSArray victim = new COSArray(COSInteger.THREE);
        assertThrows(IndexOutOfBoundsException.class, () -> victim.getObject(1));
    }

    @Test
    public void getObjectWithClassNullElement()
    {
        COSArray victim = new COSArray();
        victim.growToSize(1);
        assertNull(victim.getObject(0, COSName.class));
    }

    @Test
    public void getObjectWithClassDereferencesIndirect()
    {
        COSArray victim = new COSArray(new IndirectCOSObjectReference(10, 0, COSName.ANNOT));
        assertSame(COSName.ANNOT, victim.getObject(0, COSName.class));
    }

    @Test
    public void getObjectWithClassWrongType()
    {
        COSArray victim = new COSArray(COSInteger.THREE);
        assertNull(victim.getObject(0, COSName.class));
    }

    @Test
    public void toFloatNullElement()
    {
        COSArray victim = new COSArray(COSInteger.ONE);
        victim.growToSize(2);
        float[] array = victim.toFloatArray();
        assertEquals(2, array.length);
        assertEquals(1f, array[0], 0);
        assertEquals(0f, array[1], 0);
    }
}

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

package org.sejda.sambox.pdmodel.interactive.form;

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;

import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSBase;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSNumber;
import org.sejda.sambox.util.ObjectIdUtils;

/**
 * A PDField factory.
 */
public final class PDFieldFactory
{
    private PDFieldFactory()
    {
    }

    private static final String FIELD_TYPE_TEXT = "Tx";
    private static final String FIELD_TYPE_BUTTON = "Btn";
    private static final String FIELD_TYPE_CHOICE = "Ch";
    private static final String FIELD_TYPE_SIGNATURE = "Sig";

    /**
     * Creates and sets it as a child of the given parent {@link PDNonTerminalField}. The field
     * points to the parent before its type is resolved, so it inherits from the given parent and
     * not from the one in its Parent entry, if any.
     *
     * @param form
     * @param field
     * @param parent
     * @return
     */
    public static PDField createFieldAddingChildToParent(PDAcroForm form, COSDictionary field,
            PDNonTerminalField parent)
    {
        ofNullable(parent).ifPresent(p -> field.setItem(COSName.PARENT, p));
        PDField retField = createField(form, field, parent);
        ofNullable(parent).ifPresent(p -> p.addChild(retField));
        return retField;
    }

    /**
     * Creates a {@link PDField} subclass from the given field.
     *
     * @param form the form that the field is part of
     * @param field the dictionary representing a field element
     * @param parent the parent node of the node to be created
     * @return the corresponding PDField instance
     */
    public static PDField createField(PDAcroForm form, COSDictionary field,
            PDNonTerminalField parent)
    {
        // a non terminal field might have a field type that applies to its descendants, so we check it first (PDFBOX-3898)
        if (hasKidFields(field))
        {
            return new PDNonTerminalField(form, field, parent);
        }
        String fieldType = findFieldType(field);
        if (FIELD_TYPE_CHOICE.equals(fieldType))
        {
            return createChoiceSubType(form, field, parent);
        }
        if (FIELD_TYPE_TEXT.equals(fieldType))
        {
            return new PDTextField(form, field, parent);
        }
        if (FIELD_TYPE_SIGNATURE.equals(fieldType))
        {
            return new PDSignatureField(form, field, parent);
        }
        if (FIELD_TYPE_BUTTON.equals(fieldType))
        {
            return createButtonSubType(form, field, parent);
        }
        return new PDNonTerminalField(form, field, parent);
    }

    /**
     * @return true if any of the kids is a field: it has a field name and its Parent is the given
     * field, as Acrobat reads it. Other kids are widget annotations
     */
    private static boolean hasKidFields(COSDictionary field)
    {
        COSArray kids = field.getDictionaryObject(COSName.KIDS, COSArray.class);
        return nonNull(kids) && kids.stream().filter(Objects::nonNull).map(COSBase::getCOSObject)
                .anyMatch(kid -> kid instanceof COSDictionary dictionary && nonNull(
                        dictionary.getString(COSName.T))
                        && dictionary.getDictionaryObject(COSName.PARENT, COSDictionary.class)
                        == field);
    }

    public static PDNonTerminalField createNonTerminalField(PDAcroForm form, COSDictionary field,
                                      PDNonTerminalField parent)
    {
        return new PDNonTerminalField(form, field, parent);
    }

    private static PDField createChoiceSubType(PDAcroForm form, COSDictionary field,
            PDNonTerminalField parent)
    {
        if ((fieldFlags(field) & PDChoice.FLAG_COMBO) != 0)
        {
            return new PDComboBox(form, field, parent);
        }
        return new PDListBox(form, field, parent);
    }

    private static PDField createButtonSubType(PDAcroForm form, COSDictionary field,
            PDNonTerminalField parent)
    {
        COSBase inheritedFlags = findInheritable(field, COSName.FF);
        int flags = toFlags(inheritedFlags);
        // SAMBOX specific: check kids for /Ff flags, if missing on field and its ancestors, to correctly detect malformed radio buttons
        if (isNull(inheritedFlags))
        {
            if (field.containsKey(COSName.KIDS))
            {
                COSArray kids = field.getDictionaryObject(COSName.KIDS, COSArray.class);
                if (kids != null && !kids.isEmpty())
                {
                    COSDictionary kidDict = kids.getObject(0, COSDictionary.class);
                    if (nonNull(kidDict))
                    {
                        if (kidDict.containsKey(COSName.FF))
                        {
                            flags = kidDict.getInt(COSName.FF, 0);
                        }
                    }
                }
            }
        }
        if ((flags & PDButton.FLAG_RADIO) != 0)
        {
            return new PDRadioButton(form, field, parent);
        }
        if ((flags & PDButton.FLAG_PUSHBUTTON) != 0)
        {
            return new PDPushButton(form, field, parent);
        }
        return new PDCheckBox(form, field, parent);
    }

    /**
     * @return the flags of the field, its own or those of the closest ancestor that has them,
     * following the Parent entries
     */
    static int fieldFlags(COSDictionary field)
    {
        return toFlags(findInheritable(field, COSName.FF));
    }

    private static int toFlags(COSBase value)
    {
        return value instanceof COSNumber number ? number.intValue() : 0;
    }

    /**
     * @return the value of an inheritable attribute, taken from the field or from the closest
     * ancestor that has it. Null if none has it
     */
    private static COSBase findInheritable(COSDictionary field, COSName key)
    {
        Set<COSDictionary> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        COSDictionary current = field;
        while (nonNull(current) && visited.add(current))
        {
            COSBase value = current.getDictionaryObject(key);
            if (nonNull(value))
            {
                return value;
            }
            current = current.getDictionaryObject(COSName.PARENT, COSDictionary.class);
        }
        return null;
    }

    private static String findFieldType(COSDictionary dic)
    {
        return findFieldType(dic, new HashSet<>());
    }

    private static String findFieldType(COSDictionary dic, Set<String> visitedObjectIds)
    {
        String retval = dic.getNameAsString(COSName.FT);
        if (retval == null)
        {
            COSDictionary parent = dic.getDictionaryObject(COSName.PARENT, COSName.P,
                    COSDictionary.class);
            
            if (parent != null && parent != dic)
            {
                String objId = ObjectIdUtils.getObjectIdOf(dic);
                if(!objId.isBlank() && visitedObjectIds.contains(objId))
                {
                    // prevent infinite recursion
                    return null;
                }

                visitedObjectIds.add(objId);
                
                retval = findFieldType(parent, visitedObjectIds);
            }
        }
        return retval;
    }
}

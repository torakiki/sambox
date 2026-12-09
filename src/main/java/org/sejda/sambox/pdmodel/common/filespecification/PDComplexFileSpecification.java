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
package org.sejda.sambox.pdmodel.common.filespecification;

import static java.util.Optional.ofNullable;

import java.util.List;
import java.util.Objects;

import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.pdmodel.common.PDDictionaryWrapper;

/**
 * This represents a file specification.
 *
 * @author Ben Litchfield
 */
public class PDComplexFileSpecification extends PDDictionaryWrapper implements PDFileSpecification
{
    private static final List<COSName> FILE_NAME_KEYS = List.of(COSName.UF, COSName.F, COSName.DOS,
            COSName.MAC, COSName.UNIX);

    /**
     * @param dict The file specification dictionary.
     */
    public PDComplexFileSpecification(COSDictionary dict)
    {
        super(ofNullable(dict).orElseGet(COSDictionary::new));
        getCOSObject().setItem(COSName.TYPE, COSName.FILESPEC);
    }

    /**
     * Preferred method for getting the filename: the UF entry, then F, then the deprecated DOS, Mac and Unix entries.
     *
     * @return The preferred file name or null if none of the entries is a string.
     */
    public String getFilename()
    {
        return FILE_NAME_KEYS.stream().map(getCOSObject()::getString)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * This will get the unicode file name.
     *
     * @return The file name.
     */
    public String getFileUnicode()
    {
        return getCOSObject().getString(COSName.UF);
    }

    /**
     * This will set the unicode file name. If you call this, then do not forget to also call {@link
     * #setFile(java.lang.String) setFile(String)} or the attachment will not be visible on some
     * viewers.
     *
     * @param file The name of the file.
     */
    public void setFileUnicode(String file)
    {
        getCOSObject().setString(COSName.UF, file);
    }

    @Override
    public String getFile()
    {
        return getCOSObject().getString(COSName.F);
    }

    /**
     * This will set the file name. You should also call {@link #setFileUnicode(java.lang.String)
     * setFileUnicode(String)} for cross-platform and cross-language compatibility.
     *
     * @param file The name of the file.
     */
    @Override
    public void setFile(String file)
    {
        getCOSObject().setString(COSName.F, file);
    }

    /**
     * This will get the name representing a Dos file.
     *
     * @return The file name.
     * @deprecated The DOS entry is deprecated in PDF 2.0, use {@link #getFilename()}.
     */
    @Deprecated
    public String getFileDos()
    {
        return getCOSObject().getString(COSName.DOS);
    }

    /**
     * This will set name representing a dos file.
     *
     * @param file The name of the file.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setFileDos(String file)
    {
        getCOSObject().setString(COSName.DOS, file);
    }

    /**
     * This will get the name representing a Mac file.
     *
     * @return The file name.
     * @deprecated The Mac entry is deprecated in PDF 2.0, use {@link #getFilename()}.
     */
    @Deprecated
    public String getFileMac()
    {
        return getCOSObject().getString(COSName.MAC);
    }

    /**
     * This will set name representing a Mac file.
     *
     * @param file The name of the file.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setFileMac(String file)
    {
        getCOSObject().setString(COSName.MAC, file);
    }

    /**
     * This will get the name representing a Unix file.
     *
     * @return The file name.
     * @deprecated The Unix entry is deprecated in PDF 2.0, use {@link #getFilename()}.
     */
    @Deprecated
    public String getFileUnix()
    {
        return getCOSObject().getString(COSName.UNIX);
    }

    /**
     * This will set name representing a Unix file.
     *
     * @param file The name of the file.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setFileUnix(String file)
    {
        getCOSObject().setString(COSName.UNIX, file);
    }

    /**
     * Tell if the underlying file is volatile and should not be cached by the reader application.
     * Default: false
     *
     * @param fileIsVolatile The new value for the volatility of the file.
     */
    public void setVolatile(boolean fileIsVolatile)
    {
        getCOSObject().setBoolean(COSName.V, fileIsVolatile);
    }

    /**
     * Get if the file is volatile. Default: false
     *
     * @return True if the file is volatile attribute is set.
     */
    public boolean isVolatile()
    {
        return getCOSObject().getBoolean(COSName.V, false);
    }

    /**
     * Get the embedded file.
     *
     * @return The embedded file for this file spec.
     */
    public PDEmbeddedFile getEmbeddedFile()
    {
        return embeddedFileFor(COSName.F);
    }

    /**
     * Set the embedded file for this spec. You should also call {@link
     * #setEmbeddedFileUnicode(PDEmbeddedFile)} for cross-platform and cross-language
     * compatibility.
     *
     * @param file The file to be embedded.
     */
    public void setEmbeddedFile(PDEmbeddedFile file)
    {
        embeddedFile(COSName.F, file);
    }

    /**
     * Get the embedded dos file.
     *
     * @return The embedded dos file for this file spec.
     * @deprecated The DOS entry is deprecated in PDF 2.0, use {@link #getBestEmbeddedFile()}.
     */
    @Deprecated
    public PDEmbeddedFile getEmbeddedFileDos()
    {
        return embeddedFileFor(COSName.DOS);
    }

    /**
     * Set the embedded dos file for this spec.
     *
     * @param file The dos file to be embedded.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setEmbeddedFileDos(PDEmbeddedFile file)
    {
        embeddedFile(COSName.DOS, file);
    }

    /**
     * Get the embedded Mac file.
     *
     * @return The embedded Mac file for this file spec.
     * @deprecated The Mac entry is deprecated in PDF 2.0, use {@link #getBestEmbeddedFile()}.
     */
    @Deprecated
    public PDEmbeddedFile getEmbeddedFileMac()
    {
        return embeddedFileFor(COSName.MAC);
    }

    /**
     * Set the embedded Mac file for this spec.
     *
     * @param file The Mac file to be embedded.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setEmbeddedFileMac(PDEmbeddedFile file)
    {
        embeddedFile(COSName.MAC, file);
    }

    /**
     * Get the embedded Unix file.
     *
     * @return The embedded file for this file spec.
     * @deprecated The Unix entry is deprecated in PDF 2.0, use {@link #getBestEmbeddedFile()}.
     */
    @Deprecated
    public PDEmbeddedFile getEmbeddedFileUnix()
    {
        return embeddedFileFor(COSName.UNIX);
    }

    /**
     * Set the embedded Unix file for this spec.
     *
     * @param file The Unix file to be embedded.
     * @deprecated This method is obsolescent and should not be used by conforming writers.
     */
    @Deprecated
    public void setEmbeddedFileUnix(PDEmbeddedFile file)
    {
        embeddedFile(COSName.UNIX, file);
    }

    /**
     * Get the embedded unicode file.
     *
     * @return The embedded unicode file for this file spec.
     */
    public PDEmbeddedFile getEmbeddedFileUnicode()
    {
        return embeddedFileFor(COSName.UF);
    }

    private PDEmbeddedFile embeddedFileFor(COSName key)
    {
        return ofNullable(getCOSObject().getDictionaryObject(COSName.EF, COSDictionary.class)).map(
                        ef -> ef.getDictionaryObject(key, COSStream.class))
                .map(PDEmbeddedFile::new).orElse(null);
    }

    /**
     * Puts the file in the EF dictionary under the given key, or removes the key if the file is
     * null. An EF dictionary left empty is removed.
     */
    private void embeddedFile(COSName key, PDEmbeddedFile file)
    {
        var ef = getCOSObject().computeIfAbsent(COSName.EF, _ -> new COSDictionary(),
                COSDictionary.class);
        ef.setItem(key, file);
        if (ef.size() == 0)
        {
            getCOSObject().removeItem(COSName.EF);
        }
    }

    /**
     * Set the embedded Unicode file for this spec. If you call this, then do not forget to also
     * call {@link #setEmbeddedFile(PDEmbeddedFile)} or the attachment will not be visible on some
     * viewers.
     *
     * @param file The Unicode file to be embedded.
     */
    public void setEmbeddedFileUnicode(PDEmbeddedFile file)
    {
        embeddedFile(COSName.UF, file);
    }

    /**
     * @return the embedded file stream in the EF dictionary, looked up in the same order as {@link #getFilename()}
     */
    public PDEmbeddedFile getBestEmbeddedFile()
    {
        return FILE_NAME_KEYS.stream().map(this::embeddedFileFor).filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    /**
     * Set the file description.
     *
     * @param description The file description
     */
    public void setFileDescription(String description)
    {
        getCOSObject().setString(COSName.DESC, description);
    }

    /**
     * This will get the description.
     *
     * @return The file description.
     */
    public String getFileDescription()
    {
        return getCOSObject().getString(COSName.DESC);
    }

    /**
     * Set the collection item dictionary
     *
     * @param the collection item dictionary
     */
    public void setCollectionItem(COSDictionary dictionary)
    {
        getCOSObject().setItem(COSName.CI, dictionary);
    }

    /**
     * @return the relationship between this file and the component of the document that refers to
     * it (PDF 2.0), {@link COSName#UNSPECIFIED} if the AFRelationship entry is missing.
     */
    public COSName getAFRelationship()
    {
        return getCOSObject().getCOSName(COSName.AF_RELATIONSHIP, COSName.UNSPECIFIED);
    }

    /**
     * Sets the AFRelationship entry (PDF 2.0).
     *
     * @param relationship one of Source, Data, Alternative, Supplement, EncryptedPayload, FormData,
     *                     Schema, Unspecified or a second-class name. Null removes the entry.
     */
    public void setAFRelationship(COSName relationship)
    {
        getCOSObject().setItem(COSName.AF_RELATIONSHIP, relationship);
    }
}

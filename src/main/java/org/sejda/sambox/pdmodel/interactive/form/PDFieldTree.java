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

import static java.util.Comparator.comparing;
import static java.util.Objects.nonNull;
import static org.sejda.commons.util.RequireUtils.requireNotNullArg;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The field tree allowing a post-order iteration of the nodes.
 */
public class PDFieldTree implements Iterable<PDField>
{
    private static final Logger LOG = LoggerFactory.getLogger(PDFieldTree.class);

    private final PDAcroForm acroForm;

    /**
     * @param acroForm the AcroForm containing the fields.
     */
    public PDFieldTree(PDAcroForm acroForm)
    {
        requireNotNullArg(acroForm, "root cannot be null");
        this.acroForm = acroForm;
    }

    /**
     * @return an iterator which walks all fields in the tree, post-order.
     */
    @Override
    public Iterator<PDField> iterator()
    {
        return new FieldIterator(acroForm);
    }

    /**
     * Iterator which walks all fields in the tree, post-order.
     */
    private static final class FieldIterator implements Iterator<PDField>
    {
        private final Queue<PDField> queue = new ArrayDeque<>();
        private final Set<COSDictionary> visited = Collections.newSetFromMap(
                new IdentityHashMap<>());

        private FieldIterator(PDAcroForm form)
        {
            for (PDField field : rootFields(form))
            {
                enqueueKids(field);
            }
        }

        @Override
        public boolean hasNext()
        {
            return !queue.isEmpty();
        }

        @Override
        public PDField next()
        {
            return queue.remove();
        }

        @Override
        public void remove()
        {
            throw new UnsupportedOperationException();
        }

        private void enqueueKids(PDField node)
        {
            if (firstVisit(node, visited))
            {
                if (node instanceof PDNonTerminalField nonTerminal)
                {
                    nonTerminal.getChildren().forEach(this::enqueueKids);
                }
                queue.add(node);
            }
        }
    }

    /**
     * @return the root fields, those with a Parent last. A field with a Parent is not a root: this
     * way it is visited as a kid when its parent leads to it, and as a root only when nothing else
     * does.
     */
    private static List<PDField> rootFields(PDAcroForm form)
    {
        return form.getFields().stream().sorted(comparing(PDFieldTree::hasParent)).toList();
    }

    private static boolean hasParent(PDField field)
    {
        return nonNull(
                field.getCOSObject().getDictionaryObject(COSName.PARENT, COSDictionary.class));
    }

    /**
     * PDFBOX-5044: a field reachable more than once, for example through a loop in the Kids, is
     * visited only once. The set holds the dictionaries because a new PDField is created each
     * time.
     *
     * @return true if the field was not visited yet
     */
    private static boolean firstVisit(PDField field, Set<COSDictionary> visited)
    {
        boolean first = visited.add(field.getCOSObject());
        if (!first)
        {
            LOG.warn("Field '{}' already exists elsewhere, ignored to avoid recursion",
                    field.getFullyQualifiedName());
        }
        return first;
    }

    /**
     * @return a pre order sequential {@code Stream} over the fields of this form.
     */
    public Stream<PDField> stream()
    {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(
                new PreOrderIterator(acroForm), Spliterator.ORDERED | Spliterator.NONNULL), false);
    }

    /**
     * Iterator which walks all the fields pre order
     */
    private static final class PreOrderIterator implements Iterator<PDField>
    {
        private final Deque<PDField> queue = new ArrayDeque<>();
        private final Set<COSDictionary> visited = Collections.newSetFromMap(
                new IdentityHashMap<>());

        private PreOrderIterator(PDAcroForm form)
        {
            for (PDField field : rootFields(form))
            {
                enqueueKids(field);
            }
        }

        private void enqueueKids(PDField node)
        {
            if (firstVisit(node, visited))
            {
                queue.add(node);
                if (node instanceof PDNonTerminalField nonTerminal)
                {
                    nonTerminal.getChildren().forEach(this::enqueueKids);
                }
            }
        }

        @Override
        public boolean hasNext()
        {
            return !queue.isEmpty();
        }

        @Override
        public PDField next()
        {
            return queue.remove();
        }

        @Override
        public void remove()
        {
            throw new UnsupportedOperationException();
        }
    }
}

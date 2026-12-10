/*
 * Copyright (c) 2026 Evolveum and contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.evolveum.midpoint.client.impl.restjaxb;

import static org.testng.Assert.*;

import java.io.*;
import java.lang.annotation.Annotation;
import java.nio.charset.StandardCharsets;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import com.evolveum.midpoint.xml.ns._public.common.api_types_3.ObjectFactory;
import com.evolveum.midpoint.xml.ns._public.common.api_types_3.ObjectListType;
import com.evolveum.midpoint.xml.ns._public.common.common_3.UserType;

public class TestJaxbXmlProvider {

    private JaxbXmlProvider<Message> provider;

    @BeforeClass
    public void init() throws JAXBException {
        provider = new JaxbXmlProvider<>(JAXBContext.newInstance(Message.class));
    }

    @Test
    public void testValidXmlWithNoImmediatelyAvailableBytes() throws Exception {
        InputStream stream = new FilterInputStream(xmlStream("<message><value>response</value></message>")) {
            @Override
            public int available() {
                return 0;
            }

            @Override
            public boolean markSupported() {
                return false;
            }

            @Override
            public void reset() throws IOException {
                throw new IOException("Reset is not supported");
            }
        };
        Message message = read(stream);
        assertNotNull(message, "WP #13513: available() == 0 must not discard a valid response");
        assertEquals(message.value, "response");
    }

    @Test
    public void testValidBufferedXml() throws Exception {
        assertEquals(read(xmlStream("<message><value>buffered</value></message>")).value, "buffered");
    }

    @Test
    public void testNullStream() throws Exception {
        assertNull(read(null));
    }

    @Test
    public void testEmptyStream() throws Exception {
        assertNull(read(InputStream.nullInputStream()));
    }

    @Test
    public void testEmptyStreamWithPositiveAvailableEstimate() throws Exception {
        assertNull(read(new ByteArrayInputStream(new byte[0]) {
            @Override
            public int available() {
                return 1;
            }
        }));
    }

    @Test
    public void testMalformedXml() {
        IOException exception = expectThrows(IOException.class, () -> read(xmlStream("<message>")));
        assertTrue(exception.getCause() instanceof JAXBException);
    }

    @Test
    public void testReadFailure() {
        IOException failure = new IOException("Response read failed");
        IOException exception = expectThrows(IOException.class, () -> read(new InputStream() {
            @Override
            public int read() throws IOException {
                throw failure;
            }
        }));
        assertSame(exception, failure);
    }

    @Test
    public void testSearchResultWithNoImmediatelyAvailableBytes() throws Exception {
        JAXBContext context = JAXBContext.newInstance(ObjectFactory.class);
        ObjectListType objects = new ObjectListType();
        UserType user = new UserType();
        user.setOid("12345678-1234-1234-1234-123456789abc");
        objects.getObject().add(user);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        context.createMarshaller().marshal(new ObjectFactory().createObjectList(objects), output);
        InputStream stream = new ByteArrayInputStream(output.toByteArray()) {
            @Override
            public int available() {
                return 0;
            }
        };

        ObjectListType result = new JaxbXmlProvider<ObjectListType>(context).readFrom(
                ObjectListType.class, ObjectListType.class, new Annotation[0],
                MediaType.APPLICATION_XML_TYPE, new MultivaluedHashMap<>(), stream);

        assertNotNull(result, "A valid search response must not be discarded");
        assertEquals(result.getObject().size(), 1);
        assertTrue(result.getObject().get(0) instanceof UserType);
        assertEquals(result.getObject().get(0).getOid(), user.getOid());
    }

    private Message read(InputStream stream) throws IOException {
        return provider.readFrom(Message.class, Message.class, new Annotation[0],
                MediaType.APPLICATION_XML_TYPE, new MultivaluedHashMap<>(), stream);
    }

    private InputStream xmlStream(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }

    @XmlRootElement(name = "message")
    public static class Message {
        public String value;
    }
}

package com.careerradar.domain.port.out;

import java.util.Optional;

public interface DocumentStoragePort {

    String store(String objectKey, byte[] content, String contentType);

    Optional<byte[]> retrieve(String objectKey);
}

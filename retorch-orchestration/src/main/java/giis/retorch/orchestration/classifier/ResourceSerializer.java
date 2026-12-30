/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.model.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Reads the resources of a system from its {@code <system>SystemResources.json} file. */
public class ResourceSerializer {

    private final RetorchPaths paths;

    final ObjectMapper mapper;

    /** Deserializes the configuration files. */
    public ResourceSerializer() {
        this(new RetorchPaths());
    }

    public ResourceSerializer(RetorchPaths paths) {
        this.paths = paths;
        mapper = new ObjectMapper();
    }

    /**
     * Deserializes the JSON content from the given file into an object of the specified type.
     *
     * @param filePath the path of the file to deserialize
     * @param typeRef  the type of the object to deserialize to
     * @return the deserialized object
     * @throws IOException if an I/O error occurs reading from the file or a malformed or unmappable byte sequence is
     *                     read
     */
    public <T> T deserialize(String filePath, TypeReference<T> typeRef) throws IOException {
        String json = new String(Files.readAllBytes(Paths.get(filePath)), StandardCharsets.UTF_8);
        return mapper.readValue(json, typeRef);
    }

    /**
     * Checks that the docker image of every resource is {@code PLACEHOLDER;image}: the placeholder is the variable of
     * the TJob environment file that holds the image.
     *
     * @return one message per resource with a missing or malformed image (empty if all are valid)
     */
    public static List<String> dockerImageProblems(Collection<Resource> resources) {
        List<String> problems = new LinkedList<>();
        readImages(resources, problems::add);
        return problems;
    }

    /** Returns the image for each environment placeholder, failing on the first invalid declaration. */
    public static Map<String, String> dockerImages(Collection<Resource> resources) {
        return readImages(resources, problem -> {
            throw new IllegalStateException(problem);
        });
    }

    private static Map<String, String> readImages(Collection<Resource> resources, Consumer<String> report) {
        Map<String, String> images = new HashMap<>();
        for (Resource resource : resources) {
            String image = resource.getDockerImage();
            String[] parts = image == null ? new String[0] : image.split(";", -1);
            if (parts.length == 2 && !parts[0].trim().isEmpty() && !parts[1].trim().isEmpty()) {
                images.put(parts[0], parts[1]);
            } else {
                report.accept(String.format("The dockerImage of resource %s must be 'PLACEHOLDER;image' but is '%s'",
                        resource.getResourceID(), image));
            }
        }
        return images;
    }

    /**
     * Checks that every resource is stored under its own id, because the aggregator looks the resources up by key.
     * Resources without id are not reported here: the classifier does it.
     *
     * @return one message per resource whose key is not its resourceID (empty if all are valid)
     */
    public static List<String> keyProblems(Map<String, Resource> resources) {
        List<String> problems = new LinkedList<>();
        resources.forEach((key, resource) -> {
            if (resource != null && resource.getResourceID() != null && !key.equals(resource.getResourceID())) {
                problems.add(String.format("The key %s of the resources file must be the resourceID of its resource, %s",
                        key, resource.getResourceID()));
            }
        });
        return problems;
    }

    /**
     * Deserializes the SystemResources.json file in the /retorchresources folder into a Map of ResourceClass objects.
     *
     * @param name the name of the SystemResources.json file to deserialize
     * @return the deserialized Map of ResourceClass objects
     * @throws IOException if an I/O error occurs reading from the file or a malformed or unmappable byte sequence is
     *                     read
     */
    public Map<String, Resource> deserializeResources(String name) throws IOException {
        return deserialize(paths.resourcesFile(name).toString(), new TypeReference<Map<String, Resource>>() {
        });
    }
}

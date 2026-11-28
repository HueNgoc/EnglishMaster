package com.DACS4.EngMaster.Repository;

import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import org.bson.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.mapping.event.BeforeConvertCallback;

import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Updates.inc;

@Configuration
class MongoPersistenceConfig {
    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory databaseFactory) {
        return new MongoTransactionManager(databaseFactory);
    }

    @Bean
    BeforeConvertCallback<Object> assignNumericId(MongoDatabaseFactory databaseFactory, MongoMappingContext mappings) {
        return (entity, collection) -> {
            var metadata = mappings.getRequiredPersistentEntity(entity.getClass());
            var id = metadata.getIdProperty();
            if (id != null && id.getType() == Long.class) {
                var accessor = metadata.getPropertyAccessor(entity);
                if (accessor.getProperty(id) == null) {
                    Document sequence = databaseFactory.getMongoDatabase().getCollection("id_sequence")
                            .findOneAndUpdate(eq("_id", collection), inc("value", 1L),
                                    new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER));
                    accessor.setProperty(id, sequence.getLong("value"));
                    return accessor.getBean();
                }
            }
            return entity;
        };
    }
}

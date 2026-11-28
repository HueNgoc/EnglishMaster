package com.DACS4.EngMaster;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.data.mongodb.uri=mongodb://localhost:27017",
		"spring.data.mongodb.auto-index-creation=false"
})
class EngMasterApplicationTests {

	@Test
	void contextLoads() {
	}

}

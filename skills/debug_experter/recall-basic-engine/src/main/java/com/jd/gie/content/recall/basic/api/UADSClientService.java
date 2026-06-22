package com.jd.gie.content.recall.basic.api;

import com.jd.gie.content.recall.basic.model.data.UADSClientServiceRequest;
import com.jd.gie.content.recall.basic.model.data.UADSClientServiceResponse;

public interface UADSClientService {

    UADSClientServiceResponse getData(UADSClientServiceRequest request);

}

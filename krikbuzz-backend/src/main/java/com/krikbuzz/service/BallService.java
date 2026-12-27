
package com.krikbuzz.service;

import com.krikbuzz.dto.BallCreateRequest;
import com.krikbuzz.dto.BallResponse;

public interface BallService {

    BallResponse recordBall(
            String matchKey,
            Integer inningsNumber,
            BallCreateRequest request);
}

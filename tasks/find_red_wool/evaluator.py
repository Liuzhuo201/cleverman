"""Red wool task scoring and model feedback."""


def score(reason, tick, limit):
    if reason != "success" or tick >= limit:
        return 0
    return round(100 * (limit - tick) / limit, 4)


def milestones(obs):
    if "wool" in obs:
        yield "first sighting"


def sample(obs):
    return obs.get("wool")


SAMPLE_LABEL = "wool"

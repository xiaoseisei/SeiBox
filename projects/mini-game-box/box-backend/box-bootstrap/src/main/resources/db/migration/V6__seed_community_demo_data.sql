alter table mini_community_post
    add column if not exists like_count integer not null default 0;

create table if not exists mini_community_post_tag (
    id bigserial primary key,
    post_id bigint not null references mini_community_post(id) on delete cascade,
    tag varchar(64) not null,
    sort_order integer not null default 0
);

create table if not exists mini_community_post_image (
    id bigserial primary key,
    post_id bigint not null references mini_community_post(id) on delete cascade,
    image_url varchar(512) not null,
    sort_order integer not null default 0
);

insert into mini_community_post (id, user_id, game_id, title, content, cover_url, like_count, status)
values
    (1, 1, 1, '像素冒险试玩反馈', '今天把像素冒险通关了，手感很顺，特别适合碎片时间来一局。', '/static/community/pixel-1.png', 12, 'PUBLISHED'),
    (2, 1, 2, '星际守望联动评测', '星际守望的支付和背包链路已经打通，适合验证完整闭环。', '/static/community/event-1.png', 24, 'PUBLISHED'),
    (3, 1, 2, '隐藏关卡讨论', '谁想一起去研究一下星际守望里那个神秘入口？', '', 5, 'PUBLISHED')
on conflict (id) do update
set user_id = excluded.user_id,
    game_id = excluded.game_id,
    title = excluded.title,
    content = excluded.content,
    cover_url = excluded.cover_url,
    like_count = excluded.like_count,
    status = excluded.status;

insert into mini_community_post_tag (post_id, tag, sort_order)
select seed.post_id, seed.tag, seed.sort_order
from (
    values
        (1, '像素', 0),
        (1, '休闲', 1),
        (1, '像素冒险', 2),
        (2, '社区活动', 0),
        (2, '内购', 1),
        (3, '攻略交流', 0),
        (3, '游戏讨论', 1)
) as seed(post_id, tag, sort_order)
where not exists (
    select 1
    from mini_community_post_tag existing
    where existing.post_id = seed.post_id
      and existing.tag = seed.tag
);

insert into mini_community_post_image (post_id, image_url, sort_order)
select seed.post_id, seed.image_url, seed.sort_order
from (
    values
        (1, '/static/community/pixel-1.png', 0),
        (2, '/static/community/event-1.png', 0),
        (2, '/static/community/event-2.png', 1)
) as seed(post_id, image_url, sort_order)
where not exists (
    select 1
    from mini_community_post_image existing
    where existing.post_id = seed.post_id
      and existing.image_url = seed.image_url
);

insert into mini_community_comment (post_id, user_id, content)
select seed.post_id, seed.user_id, seed.content
from (
    values
        (1, 1, '这个版本现在能稳定跑。'),
        (1, 1, '后续可以继续补成真实存档与分享闭环。'),
        (2, 1, '支付链路先跑通，再补回执和库存。')
) as seed(post_id, user_id, content)
where not exists (
    select 1
    from mini_community_comment existing
    where existing.post_id = seed.post_id
      and existing.user_id = seed.user_id
      and existing.content = seed.content
);

select setval(pg_get_serial_sequence('mini_community_post', 'id'), coalesce((select max(id) from mini_community_post), 1), true);
select setval(pg_get_serial_sequence('mini_community_post_tag', 'id'), coalesce((select max(id) from mini_community_post_tag), 1), true);
select setval(pg_get_serial_sequence('mini_community_post_image', 'id'), coalesce((select max(id) from mini_community_post_image), 1), true);
select setval(pg_get_serial_sequence('mini_community_comment', 'id'), coalesce((select max(id) from mini_community_comment), 1), true);

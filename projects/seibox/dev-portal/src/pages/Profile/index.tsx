import { useEffect, useState } from 'react';
import { useNavigate } from 'umi';
import {
  Card,
  Typography,
  Avatar,
  Descriptions,
  Tag,
  Button,
  Divider,
  Space,
  message,
  Modal,
} from 'antd';
import {
  UserOutlined,
  LogoutOutlined,
  LockOutlined,
  SafetyOutlined,
} from '@ant-design/icons';
import { authFetch } from '@/services/auth';
import { logout as apiLogout, getCurrentNickname } from '@/services/auth';

const { Title, Text } = Typography;

interface UserProfile {
  userId: number;
  username: string;
  nickname: string;
  avatarUrl: string;
  role: string;
}

const ROLE_MAP: Record<string, { label: string; color: string }> = {
  user: { label: '玩家', color: 'default' },
  developer: { label: '开发者', color: 'blue' },
  admin: { label: '管理员', color: 'red' },
};

export default function ProfilePage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [logoutModalOpen, setLogoutModalOpen] = useState(false);
  const navigate = useNavigate();

  useEffect(() => {
    (async () => {
      try {
        const data = await authFetch('/api/auth/me');
        setProfile(data);
      } catch {
        navigate('/login', { replace: true });
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  const handleLogout = async () => {
    try {
      setLogoutModalOpen(false);
      await apiLogout();
      message.success('已退出登录');
      navigate('/login', { replace: true });
    } catch {
      message.error('退出失败');
    }
  };

  if (loading) return null;

  if (!profile) return null;

  const roleInfo = ROLE_MAP[profile.role] || { label: profile.role, color: 'default' };

  return (
    <div style={{ maxWidth: 640, margin: '0 auto', padding: '24px 0' }}>
      {/* 个人信息卡片 */}
      <Card
        style={{ borderRadius: 16, marginBottom: 16 }}
        bordered={false}
      >
        <div style={{ textAlign: 'center', marginBottom: 24 }}>
          <Avatar
            size={72}
            icon={<UserOutlined />}
            style={{ backgroundColor: '#1677ff', marginBottom: 12 }}
          />
          <Title level={4} style={{ marginBottom: 4 }}>
            {profile.nickname}
          </Title>
          <Tag color={roleInfo.color}>{roleInfo.label}</Tag>
        </div>

        <Descriptions column={1} labelStyle={{ color: '#8c8c8c' }}>
          <Descriptions.Item label="用户名">{profile.username}</Descriptions.Item>
          <Descriptions.Item label="用户 ID">{profile.userId}</Descriptions.Item>
          <Descriptions.Item label="昵称">{profile.nickname}</Descriptions.Item>
        </Descriptions>
      </Card>

      {/* 账户安全卡片 */}
      <Card
        title={
          <Space>
            <SafetyOutlined />
            <span>账户安全</span>
          </Space>
        }
        style={{ borderRadius: 16, marginBottom: 16 }}
        bordered={false}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            padding: '8px 0',
          }}
        >
          <Space>
            <LockOutlined style={{ color: '#8c8c8c' }} />
            <div>
              <Text strong>修改密码</Text>
              <br />
              <Text type="secondary" style={{ fontSize: 12 }}>
                定期更换密码可以提高账户安全性
              </Text>
            </div>
          </Space>
          <Button disabled>更改</Button>
        </div>
      </Card>

      {/* 退出登录 */}
      <Card
        style={{ borderRadius: 16, borderColor: '#ffccc7' }}
        bordered={true}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
          }}
        >
          <Space>
            <LogoutOutlined style={{ color: '#ff4d4f', fontSize: 18 }} />
            <div>
              <Text strong style={{ color: '#ff4d4f' }}>
                退出登录
              </Text>
              <br />
              <Text type="secondary" style={{ fontSize: 12 }}>
                登出后将需要重新登录才能访问开发者门户
              </Text>
            </div>
          </Space>
          <Button
            danger
            type="primary"
            onClick={() => setLogoutModalOpen(true)}
          >
            退出登录
          </Button>
        </div>
      </Card>

      <Modal
        title="确认退出登录"
        open={logoutModalOpen}
        onOk={handleLogout}
        onCancel={() => setLogoutModalOpen(false)}
        okText="退出"
        cancelText="取消"
        okButtonProps={{ danger: true }}
      >
        <p>退出后需要重新登录才能访问开发者门户，确定要退出吗？</p>
      </Modal>
    </div>
  );
}
